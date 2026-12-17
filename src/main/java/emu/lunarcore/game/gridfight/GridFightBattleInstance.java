package emu.lunarcore.game.gridfight;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.avatar.GameAvatar;
import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.player.PlayerGameInstance;
import emu.lunarcore.game.player.lineup.PlayerTempLineup;
import emu.lunarcore.game.trial.TrialAvatar;
import emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus;
import emu.lunarcore.proto.BattleStatisticsOuterClass.BattleStatistics;
import emu.lunarcore.proto.gridfight4752.GridFightProtocol4752.*;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;

/** Battle lifetime only. The normal maze scene, owned party, equipment and HP/SP remain untouched. */
public final class GridFightBattleInstance extends PlayerGameInstance {
    private static final class BoardTrial extends TrialAvatar {
        BoardTrial(Player player,emu.lunarcore.data.excel.SpecialAvatarExcel special,emu.lunarcore.data.excel.AvatarExcel excel){super(player,special,excel);}
        @Override public boolean equipItem(emu.lunarcore.game.inventory.GameItem item){
            int slot=item.getEquipSlot();if(slot==0)return false;getEquips().put(slot,item);return true;
        }
    }
    private final GridFightManager manager;
    private final Run run;
    private final int battleId;
    private GridFightBattleInstance(Player player,GridFightManager manager,Run run,int battleId){setPlayer(player);this.manager=manager;this.run=run;this.battleId=battleId;}
    public record Created(Battle battle,GridFightBattleInstance instance,SceneBattleInfo payload) {}

    static Created create(Player player,GridFightManager manager,Run run,GridFightEngine engine)throws Exception {
        if(!GridFightBattlePlans.validForecast(run,engine))return null;
        var node=engine.node(run);var stage=node==null?null:GameData.getStageExcelMap().get(node.stageId());if(stage==null)return null;
        var c=engine.data();var lineup=new PlayerTempLineup(player);
        var battle=new Battle(player,lineup,stage,false);battle.setWorldLevel(player.getWorldLevel());
        var payload=SceneBattleInfo.newInstance().setStageId(stage.getId()).setBattleId(battle.getId()).setWorldLevel(player.getWorldLevel())
            .setLogicRandomSeed(GridFightEngine.next(run,32766)+1);
        int penaltyId=GridFightEncounters.penalty(run,engine);
        var penalty=c.penalties.get(penaltyId);if(penalty!=null&&penalty.has("TotalTurn"))payload.setRoundsLimit((int)penalty.getAsJsonObject("TotalTurn").get("Value").getAsDouble());
        var grid=payload.getMutableBattleGridFightData().setSeason(run.season).setDivisionId(run.divisionId).setGridFightLineupHp(run.hp)
            .setMaxActiveRoleCount(engine.battleCapacity(run)).setPenaltyBonusRuleId(penaltyId).setIsOverlock(run.overlock)
            .setEnemyDifficultyLevel(GridFightEncounters.difficulty(run,engine));
        grid.getMutableNodeInfo().setRouteId(run.routeId).setChapterId(node.chapter()).setSectionId(node.section()).setNodeType(c.nodeType(node));
        if(run.portal!=0)grid.getMutableGridFightPortalBuffList().next().setPortalBuffId(run.portal);
        for(int id:run.investments)grid.getMutableSyncAugmentInfo().next().setAugmentId(id);
        for(var entry:GridFightInvestmentBattle.flagValues(run).entrySet())grid.getMutableRoleSavedValues().next().setKey(entry.getKey()).setValue(entry.getValue());
        var combat=GridFightCombatTransforms.project(run,engine);
        var active=combat.roles.stream().filter(r->r.position>=1&&r.position<=13).sorted(Comparator.comparingInt(r->r.position)).toList();
        var layers=new HashMap<Integer,Integer>();
        for(var trait:GridFightTraits.activations(combat,c)){
            layers.put(trait.id(),trait.layer());var target=grid.getMutableGridFightTraitInfo().next().setTraitId(trait.id()).setLayer(trait.layer());
            for(var role:trait.members())target.getMutableMemberList().next().setMemberRoleUniqueId(role.id).setMemberRoleId(role.roleId).setMemberTypeValue(1);
            // Native member type2 is an NPC; NPC identities must never be resolved as avatars.
            for(var npc:trait.npcMembers())target.getMutableMemberList().next().setMemberRoleUniqueId(npc.id).setMemberRoleId(npc.npcId).setMemberTypeValue(2);
            GridFightXianzhou.battle(run,combat,c,target);
            GridFightTrailblaze.battle(run,target);
        }
        int frontIndex=0,backIndex=0;
        for(var role:active){
            var basic=c.roles.get(role.roleId);int avatarId=number(basic,"AvatarID");GameAvatar avatar=player.getAvatarById(avatarId);
            if(avatar==null||c.tutorial(run.divisionId)&&number(c.tutorials.get(run.divisionId),"IsAlltrial")!=0){
                var special=GameData.getSpecialAvatarExcelMap().get(number(basic,"SpecialAvatarID"),player.getWorldLevel());
                var excel=special==null?null:GameData.getAvatarExcelMap().get(special.getAvatarID());if(excel==null)return null;
                avatar=new BoardTrial(player,special,excel); // No owned/temp registration, item saves, or normal inventory sync packets.
            }
            boolean front=role.position<=4;
            var encoded=BattleAvatar.parseFrom(avatar.toBattleProto(lineup,front?frontIndex++:backIndex++).toByteArray())
                .setHp(10000).setId(avatarId).setAvatarTypeValue(front&&"Back".equals(basic.get("FrontBackType").getAsString())?3:7);
            if(front)payload.addBattleAvatarList(encoded);else grid.addBackgroundAvatarList(encoded);
            var info=grid.getMutableGridGameRoleList().next().setUniqueId(role.id).setRoleId(role.roleId).setAvatarId(avatarId).setRoleStar(role.star).setPos(role.position);
            for(var entry:GridFightInvestmentProperties.values(combat,role,c).entrySet())info.getMutableConvertPropertyToFixpoint().next().setKey(entry.getKey()).setValue(entry.getValue());
            int inactive=0;for(int trait:GridFightEquipment.traits(combat,c,role))if(layers.getOrDefault(trait,0)==0)inactive++;
            info.getMutableBattleExtInfo().getMutableModeInfo().setMode(inactive).setIHHNLLAJAGB(GridFightSpotLights.forRole(combat,role.id));info.getMutableBattleExtInfo().getMutableStateInfo();
            for(int unique:role.equipmentIds){var equipment=GridFightEquipment.item(combat,unique);if(equipment!=null)info.getMutableRoleEquipmentList().next().setUniqueId(unique).setGridFightEquipmentId(equipment.equipmentId);}
        }
        if(frontIndex==0)return null;grid.setActiveRoleCount(active.size()+GridFightNpcs.count(run));GridFightCameo.battle(run,grid);
        for(var planned:run.battleWaves){
            var wave=payload.getMutableMonsterWaveList().next().setBattleWaveId(planned.id);
            wave.getMutableMonsterParam().setMonsterWorldLevel(planned.formationId).setEliteGroup(run.battleEliteGroup).setSupplementalEliteGroup(planned.formationId==3?846:0);
            for(var monster:planned.monsters){var m=wave.getMutableMonsterList().next().setMonsterId(monster.id);var extra=m.getMutableExtraInfo().getMutableGridFightInfo().setRoleStar(monster.star);
                for(int orb:monster.orbIds)extra.getMutableDropList().next().setDropTypeValue(6).setItemId(orb).setNum(1);
            }
        }
        // No season talent buffs are applied to an account that has not earned those talents.
        var baseline=GameData.getMazeBuffExcelMap().get(35509001,1);if(baseline==null)return null;
        payload.addBuffList(BattleBuff.parseFrom(new emu.lunarcore.game.battle.MazeBuff(35509001,1,-1,0xffffffff).toProto().toByteArray()));
        for(int projId:run.summonedProjections){
            var proj=c.projections.get(projId);int mb=proj==null?0:number(proj,"MazebuffID");
            if(mb>0&&GameData.getMazeBuffExcelMap().get(mb,1)!=null)payload.addBuffList(BattleBuff.parseFrom(new emu.lunarcore.game.battle.MazeBuff(mb,1,-1,0xffffffff).toProto().toByteArray()));
        }
        for(int buff:GridFightTrailblaze.buffs(run,c)){
            if(GameData.getMazeBuffExcelMap().get(buff,1)==null)return null;
            payload.addBuffList(BattleBuff.parseFrom(new emu.lunarcore.game.battle.MazeBuff(buff,1,-1,0xffffffff).toProto().toByteArray()));
        }
        for(int key=1;key<=5;key++)payload.getMutableBattleTargetInfo().next().setKey(key).getMutableValue();
        return new Created(battle,new GridFightBattleInstance(player,manager,run,battle.getId()),payload);
    }
    @Override public boolean allowOrdinaryBattleDrops(Battle battle){return false;}
    @Override public boolean allowOwnedAvatarBattleUpdates(Battle battle){return false;}
    @Override public boolean allowBattleDefeatTeleport(Battle battle){return false;}
    @Override public void onBattleStart(Battle battle) {}
    @Override public void onBattleFinish(Battle battle,BattleEndStatus status,BattleStatistics statistics){
        if(battle.getId()==battleId&&run.battleId==battleId)manager.finishBattle(run,battle,status,statistics);
    }
    @Override public void onLeave() { /* Board progress is persisted by its manager; leaving a battle cannot award a clear. */ }
}
