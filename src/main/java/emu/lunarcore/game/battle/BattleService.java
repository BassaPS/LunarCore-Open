package emu.lunarcore.game.battle;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import emu.lunarcore.GameConstants;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.CocoonExcel;
import emu.lunarcore.data.excel.StageExcel;
import emu.lunarcore.game.avatar.GameAvatar;
import emu.lunarcore.game.battle.skills.MazeSkill;
import emu.lunarcore.game.enums.StageType;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.scene.entity.EntityMonster;
import emu.lunarcore.game.scene.entity.EntityProp;
import emu.lunarcore.game.scene.entity.GameEntity;
import emu.lunarcore.proto.AvatarPropertyOuterClass.AvatarProperty;
import emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus;
import emu.lunarcore.proto.BattleStatisticsOuterClass.BattleStatistics;
import emu.lunarcore.server.game.BaseGameService;
import emu.lunarcore.server.game.GameServer;
import emu.lunarcore.server.packet.send.*;
import it.unimi.dsi.fastutil.ints.IntSet;

public class BattleService extends BaseGameService {

    public BattleService(GameServer server) {
        super(server);
    }

    public void attack(Player player, int casterId, int attackedGroupId, MazeSkill castedSkill, IntSet hitTargets, IntSet assistMonsters) {
        // Setup variables
        List<GameEntity> targets = new ArrayList<>();
        GameAvatar castingAvatar = null;
        
        // Check if attacker is the player or not
        if (player.getScene().getAvatarEntityIds().contains(casterId)) {
            // Get casting avatar
            castingAvatar = player.getCurrentLeaderAvatar();
            
            // Player is the attacker, add hit targets to the battle
            for (int entityId : hitTargets) {
                GameEntity entity = player.getScene().getEntities().get(entityId);
                
                if (entity != null) {
                    targets.add(entity);
                }
            }
        } else {
            // A monster attacked the player -> Check if player is ambushed first
            boolean isAmbushed = false;
            
            for (int entityId : hitTargets) {
                if (player.getScene().getAvatarEntityIds().contains(entityId)) {
                    isAmbushed = true;
                    break;
                }
            }
            
            // Start battle if player has been ambushed
            if (isAmbushed) {
                GameEntity entity = player.getScene().getEntities().get(casterId);
                
                if (entity != null) {
                    targets.add(entity);
                }
            } else {
                // Skip battle since the monster didnt attack anyone
                player.sendPacket(new PacketSceneCastSkillScRsp(attackedGroupId));
                return;
            }
        }
        
        // Skip battle if no attacked entities detected
        if (targets.size() == 0) {
            player.sendPacket(new PacketSceneCastSkillScRsp(attackedGroupId));
            return;
        }
        
        // Separate entities into monster list
        Set<EntityMonster> monsters = new HashSet<>();
        
        // Destroy props
        for (var it = targets.iterator(); it.hasNext();) {
            GameEntity entity = it.next();
            
            if (entity instanceof EntityMonster monster) {
                monsters.add(monster);
            } else if (entity instanceof EntityProp prop) {
                it.remove();
                player.getScene().destroyProp(prop);
            } else {
                it.remove();
            }
        }
        
        // Check if we are using a skill that doesnt trigger a battle
        if (castedSkill != null && !castedSkill.isTriggerBattle()) {
            // Apply buffs to monsters
            castedSkill.onCastHit(player.getCurrentLeaderAvatar(), targets);
            // Skip battle if our technique does not trigger a battle
            player.sendPacket(new PacketSceneCastSkillScRsp(attackedGroupId));
            return;
        }
        
        // Start battle
        if (monsters.size() > 0) {
            // Maze skill attack event
            if (castedSkill != null && castingAvatar != null) {
                castedSkill.onAttack(castingAvatar, targets);
            }
            
            // Skip battle if monsters were killed
            if (monsters.stream().filter(m -> m.isAlive()).count() == 0) {
                if (player.getInstance() != null) {
                    player.getInstance().onAdventureMonstersDefeated(List.copyOf(monsters));
                }
                player.sendPacket(new PacketSceneCastSkillScRsp(attackedGroupId));
                return;
            }
            
            // Add any assisting monsters from monster assist list
            for (int entityId : assistMonsters) {
                GameEntity entity = player.getScene().getEntities().get(entityId);
                
                if (entity != null && entity instanceof EntityMonster monster) {
                    monsters.add(monster);
                }
            }
            
            // Create battle and add npc monsters to it
            Battle battle = new Battle(player, player.getLineupManager().getCurrentLineup(), monsters);
            
            // Make sure we have at least one stage for the battle
            if (battle.getStage() == null) {
                player.sendPacket(new PacketSceneCastSkillScRsp());
                return;
            }
            
            // Add buffs to battle
            if (castingAvatar != null) {
                // The player is the one attacking
                if (castedSkill != null) {
                    // Get elemental weakness debuff id
                    int buffId = castingAvatar.getExcel().getDamageType().getEnterBattleBuff();
                    
                    // Replace with a special debuff that ignores all toughness
                    if (castedSkill.hasAdventureModifier("ADV_StageAbility_Maze_IgnoreWeakness_MazeSkillMark")) {
                        buffId = 1000119;
                    }
                    
                    // Add buff to battle
                    MazeBuff buff = battle.addBuff(buffId, battle.getLineup().getLeader());
                    if (buff != null) {
                        buff.addTargetIndex(battle.getLineup().getLeader());
                        buff.addDynamicValue("SkillIndex", castedSkill.getIndex());
                    }
                }
            } else {
                // Ambush debuff (from monsters)
                battle.addBuff(GameConstants.BATTLE_AMBUSH_BUFF_ID, -1, 1);
            }
            
            // Player game instance callback
            if (player.getInstance() != null) {
                player.getInstance().onBattleStart(battle);
            }
            
            // Set battle and send rsp packet
            player.setBattle(battle);
            player.getCombatAnalyticsManager().onBattleStart(battle);
            player.sendPacket(new PacketSceneCastSkillScRsp(battle, attackedGroupId));
            return;
        }
        
        // Send packet
        player.sendPacket(new PacketSceneCastSkillScRsp(attackedGroupId));
    }
    
    public Battle startBattle(Player player, int stageId, int worldLevel) {
        // Sanity check to make sure player isnt in a battle
        if (player.isInBattle()) {
            return null;
        }
        
        // Use stage event if found
        var configEvent = GameData.getPlaneEventExcelMap().get(stageId, worldLevel);
        int battleStageId = stageId;
        
        if (configEvent != null) {
            battleStageId = configEvent.getStageId();
        }
        
        // Get stage
        StageExcel stage = GameData.getStageExcelMap().get(battleStageId);
        if (stage == null) return null;

        // Create new battle for player
        Battle battle = new Battle(player, player.getCurrentLineup(), stage);
        player.setBattle(battle);
        player.getCombatAnalyticsManager().onBattleStart(battle);
        
        // Player game instance callback
        if (player.getInstance() != null) {
            player.getInstance().onBattleStart(battle);
        }
        
        // Send packet
        return battle;
    }
    
    public Battle startCocoon(Player player, int cocoonId, int worldLevel, int wave) {
        // Sanity check to make sure player isnt in a battle
        if (player.isInBattle()) {
            return null;
        }
        
        // Get cocoon data
        CocoonExcel cocoonExcel = GameData.getCocoonExcelMap().get(cocoonId, worldLevel);
        if (cocoonExcel == null) {
            return null;
        }
        
        // Get waves
        wave = Math.min(Math.max(1, wave), cocoonExcel.getMaxChallengeCnt());
        
        // Sanity check stamina
        int cost = cocoonExcel.getStaminaCost() * wave;
        if (player.getStamina() < cost) {
            return null;
        }
        
        // Get stages from cocoon
        List<StageExcel> stages = new ArrayList<>();
        
        for (int i = 0; i < wave; i++) {
            StageExcel stage = GameData.getStageExcelMap().get(cocoonExcel.getRandomStage());
            
            if (stage != null) {
                stages.add(stage);
            }
        }
        
        // Sanity
        if (stages.size() <= 0) {
            return null;
        }
        
        // Build battle from cocoon data
        Battle battle = new Battle(player, player.getLineupManager().getCurrentLineup(), stages);
        battle.setMappingInfoId(cocoonExcel.getMappingInfoID());
        battle.setCocoonWave(wave);
        battle.setWorldLevel(worldLevel);
        battle.setStaminaCost(cost);
        
        player.setBattle(battle);
        player.getCombatAnalyticsManager().onBattleStart(battle);

        return battle;
    }

    public Battle finishBattle(Player player, BattleEndStatus result, BattleStatistics stats) {
        // Sanity check to make sure player is in a battle
        if (!player.isInBattle()) {
            return null;
        }
        
        // Get battle object
        Battle battle = player.getBattle();
        var instance = player.getInstance();
        
        // Set results
        battle.setResult(result);
        battle.setStats(stats);
        
        // For handling battle result
        int minimumHp = 0;
        boolean updateStatus = true;
        boolean teleportToAnchor = false;
        
        // Handle result
        switch (result) {
            case BATTLE_END_WIN -> {
                // Remove monsters from the map - Could optimize it a little better
                for (var monster : battle.getNpcMonsters()) {
                    // Dont remove farmable monsters from the scene when they are defeated
                    if (monster.isFarmElement()) continue;
                    // Remove monster
                    player.getScene().removeEntity(monster);
                }
                // Drops
                getServer().getDropService().calculateDrops(battle);
                // Spend stamina
                if (battle.getStaminaCost() > 0) {
                    player.spendStamina(battle.getStaminaCost());
                }
            }
            case BATTLE_END_LOSE -> {
                // Set avatar hp to 20% if the player's party is downed
                minimumHp = 2000;
                teleportToAnchor = true;
            }
            case BATTLE_END_QUIT -> {
                updateStatus = false;
                // Only teleport back to anchor if stage is a random fight
                if (battle.getStage().getStageType() == StageType.Mainline) {
                    teleportToAnchor = true;
                }
            }
            default -> {
                updateStatus = false;
            }
        }
        
        // Check if avatar hp/sp should be updated after a battle
        if (updateStatus && (instance == null || instance.allowOwnedAvatarBattleUpdates(battle))) {
            // Set health/energy for player avatars
            for (var battleAvatar : stats.getBattleAvatarList()) {
                GameAvatar avatar = player.getAvatarById(battleAvatar.getId());
                if (avatar == null) continue;

                AvatarProperty prop = battleAvatar.getAvatarStatus();
                int currentHp = (int) Math.round((prop.getLeftHp() / prop.getMaxHp()) * 10000);
                int currentSp = (int) prop.getLeftSp() * 100;

                avatar.setCurrentHp(battle.getLineup(), Math.max(currentHp, minimumHp));
                avatar.setCurrentSp(battle.getLineup(), Math.max(currentSp, 0));
                avatar.save();
            }

            // Sync with player
            player.sendPacket(new PacketSyncLineupNotify(battle.getLineup()));

            // Clear food buffs for player
            player.removeFoodBuffs(1);
        }
        
        // Teleport to anchor if player has lost/retreated. On official servers, the player party is teleported to the nearest anchor.
        if (teleportToAnchor && (instance == null || instance.allowBattleDefeatTeleport(battle))) {
            var anchorProp = player.getScene().getNearestSpring();
            if (anchorProp != null && anchorProp.getPropInfo() != null) {
                var anchor = player.getScene().getFloorInfo().getAnchorInfo(
                        anchorProp.getPropInfo().getAnchorGroupID(), 
                        anchorProp.getPropInfo().getAnchorID()
                );
                if (anchor != null) {
                    player.moveTo(anchor.getPos());
                }
            }
        }
        
        // Player game instance callback
        if (player.getInstance() != null) {
            player.getInstance().onBattleFinish(battle, result, stats);
        }
        
        // Battle callback
        if (battle.getOnFinish() != null) {
            battle.getOnFinish().accept(battle);
        }
        
        // Done - Clear battle object from player
        player.setBattle(null);
        return battle;
    }

    public void reEnterBattle(Player player, int stageId) {
        // Sanity check to make sure player isnt in a battle
        if (player.isInBattle()) {
            player.sendPacket(new PacketReEnterLastElementStageScRsp());
            return;
        }
        
        // Get stage
        StageExcel stage = GameData.getStageExcelMap().get(stageId);
        if (stage == null || stage.getStageType() != StageType.FarmElement) {
            player.sendPacket(new PacketReEnterLastElementStageScRsp());
            return;
        }
        
        // Create new battle for player
        Battle battle = new Battle(player, player.getCurrentLineup(), stage);
        battle.setStaminaCost(GameConstants.FARM_ELEMENT_STAMINA_COST);
        player.setBattle(battle);
        player.getCombatAnalyticsManager().onBattleStart(battle);
        
        // Get mapping info id
        int mappingInfoId = ((stageId / 10) % 100) + 1100;
        int mappingInfoLevel = stageId % 10;
        var mappingInfoExcel = GameData.getMappingInfoExcelMap().get(mappingInfoId, mappingInfoLevel);
        if (mappingInfoExcel != null && mappingInfoExcel.getFarmType() != null && mappingInfoExcel.getFarmType().equals("ELEMENT")) {
            battle.setMappingInfoId(mappingInfoId);
            battle.setWorldLevel(mappingInfoLevel);
        }
        
        // Send packet
        player.sendPacket(new PacketReEnterLastElementStageScRsp(battle));
    }

    public Battle quitBattle(Player player, BattleStatistics stats) {
        if (!player.isInBattle()) return null;
        return finishBattle(player, BattleEndStatus.BATTLE_END_QUIT, stats == null ? BattleStatistics.newInstance() : stats);
    }

    public void reviveAfterRebattle(Player player) {
        if (player == null) return;
        var lineup = player.getCurrentLineup();
        if (lineup != null) {
            lineup.forEachAvatar(avatar -> {
                if (avatar.getCurrentHp(lineup) <= 0) {
                    avatar.setCurrentHp(lineup, 10000);
                    avatar.save();
                }
            });
            player.sendPacket(new PacketSyncLineupNotify(lineup));
        }
    }

    public record SweepResult(int retcode, int id, int multipleDropUsed,
                              List<emu.lunarcore.game.inventory.GameItem> baseDrops,
                              List<emu.lunarcore.game.inventory.GameItem> extraDrops) {}

    public SweepResult sweepCocoon(Player player, int cocoonId, int worldLevel) {
        if (player == null || player.isInBattle()) return new SweepResult(1, cocoonId, 0, List.of(), List.of());
        int wl = worldLevel > 0 ? worldLevel : player.getWorldLevel();
        CocoonExcel cocoon = GameData.getCocoonExcelMap().get(cocoonId, wl);
        if (cocoon == null) return new SweepResult(1, cocoonId, 0, List.of(), List.of());
        int cost = cocoon.getStaminaCost();
        if (cost > 0 && player.getStamina() < cost) return new SweepResult(1, cocoonId, 0, List.of(), List.of());
        var res = getServer().getDropService().rollMappingDrops(player, cocoon.getMappingInfoID(), wl, 1);
        if (cost > 0) player.spendStamina(cost);
        if (!res.baseDrops().isEmpty()) player.getInventory().addItems(res.baseDrops());
        if (!res.extraDrops().isEmpty()) player.getInventory().addItems(res.extraDrops());
        return new SweepResult(0, cocoonId, res.multipleDropUsed(), res.baseDrops(), res.extraDrops());
    }

    public SweepResult sweepFarmElement(Player player, int farmElementId, int worldLevel) {
        if (player == null || player.isInBattle()) return new SweepResult(1, farmElementId, 0, List.of(), List.of());
        int wl = worldLevel > 0 ? worldLevel : player.getWorldLevel();
        var excel = GameData.getFarmElementExcelMap().get(farmElementId, wl);
        if (excel == null) return new SweepResult(1, farmElementId, 0, List.of(), List.of());
        int cost = excel.getStaminaCost();
        if (cost > 0 && player.getStamina() < cost) return new SweepResult(1, farmElementId, 0, List.of(), List.of());
        var res = getServer().getDropService().rollMappingDrops(player, farmElementId, wl, 1);
        if (cost > 0) player.spendStamina(cost);
        List<emu.lunarcore.game.inventory.GameItem> combined = new ArrayList<>();
        combined.addAll(res.baseDrops());
        combined.addAll(res.extraDrops());
        if (!combined.isEmpty()) player.getInventory().addItems(combined);
        return new SweepResult(0, farmElementId, res.multipleDropUsed(), combined, List.of());
    }

    public Battle startBattleCollege(Player player, int collegeId) {
        if (player == null || player.isInBattle()) return null;
        var entry = BattleCollegeGameData.get(collegeId);
        if (entry == null) return null;
        StageExcel stage = GameData.getStageExcelMap().get(entry.stageId());
        if (stage == null) return null;

        Battle battle = new Battle(player, player.getCurrentLineup(), stage);
        List<GameAvatar> trialAvatars = new ArrayList<>();
        for (int specialId : entry.trialAvatarIds()) {
            var trial = player.getTrialManager().createTrialAvatar(specialId);
            if (trial != null) trialAvatars.add(trial);
        }
        if (!trialAvatars.isEmpty()) {
            battle.setOverrideAvatars(trialAvatars);
        }
        for (int aimId : entry.aimIds()) {
            battle.addBattleTarget(1, aimId, 0);
        }
        battle.setOnFinish(finished -> {
            if (finished.getResult() == BattleEndStatus.BATTLE_END_WIN) {
                var progress = player.getBattleExtraProgress();
                boolean newlyCompleted = progress.getFinishedBattleCollegeIds().add(entry.id());
                if (newlyCompleted && entry.rewardId() > 0) {
                    var rewardExcel = GameData.getRewardExcelMap().get(entry.rewardId());
                    if (rewardExcel != null) {
                        var rewards = rewardExcel.getRewards();
                        if (rewards != null && rewards.size() > 0) {
                            player.getInventory().addItems(rewards, true);
                        }
                    }
                }
                player.save();
            }
        });
        player.setBattle(battle);
        player.getCombatAnalyticsManager().onBattleStart(battle);
        return battle;
    }
}
