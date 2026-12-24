package emu.lunarcore.game.challenge;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Stream;

import emu.lunarcore.LunarCore;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.GameDepot;
import emu.lunarcore.data.excel.ChallengeExcel;
import emu.lunarcore.data.excel.RewardExcel;
import emu.lunarcore.game.enums.ItemMainType;
import emu.lunarcore.game.inventory.ItemParamMap;
import emu.lunarcore.game.player.BasePlayerManager;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.player.lineup.PlayerLineup;
import emu.lunarcore.proto.ChallengePeakMobLineupInfoOuterClass.ChallengePeakMobLineupInfo;
import emu.lunarcore.proto.ExtraLineupTypeOuterClass.ExtraLineupType;
import emu.lunarcore.proto.ItemOuterClass.Item;
import emu.lunarcore.proto.TakenChallengeRewardInfoOuterClass.TakenChallengeRewardInfo;
import emu.lunarcore.server.packet.Retcode;
import emu.lunarcore.server.packet.send.PacketChallengePeakGroupDataUpdateScNotify;
import emu.lunarcore.server.packet.send.PacketStartChallengeScRsp;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import lombok.Getter;
import us.hebi.quickbuf.RepeatedInt;

@Getter
public class ChallengeManager extends BasePlayerManager {
    private Int2ObjectMap<ChallengeHistory> history;
    private Int2ObjectMap<ChallengeGroupReward> takenRewards;
    
    private RepeatedInt lastLineup1;
    private RepeatedInt lastLineup2;
    private int lastFirstHalfBuff;
    private int lastSecondHalfBuff;
    
    private Int2ObjectMap<IntList> challengePeakAvatars;
    
    public ChallengeManager(Player player) {
        super(player);
        this.history = new Int2ObjectOpenHashMap<>();
        this.takenRewards = new Int2ObjectOpenHashMap<>();
        this.challengePeakAvatars = new Int2ObjectOpenHashMap<>();
    }

    public void startChallenge(int challengeId, RepeatedInt lineup1, RepeatedInt lineup2, int firstHalfBuff, int secondHalfBuff) {
        // Get challenge excel
        ChallengeExcel excel = GameData.getChallengeExcelMap().get(challengeId);
        if (excel == null) {
            getPlayer().sendPacket(new PacketStartChallengeScRsp(Retcode.CHALLENGE_NOT_EXIST));
            return;
        }
        
        // Sanity check lineups
        if (excel.getStageNum() >= 1) {
            // Get lineup
            PlayerLineup lineup = getPlayer().getLineupManager().getExtraLineupByType(ExtraLineupType.LINEUP_CHALLENGE_VALUE);
            // Set lineup
            lineup.replace(Arrays.stream(lineup1.array()).boxed().toList());
            // Make sure this lineup has avatars set
            if (lineup.getAvatars().size() == 0) {
                getPlayer().sendPacket(new PacketStartChallengeScRsp(Retcode.CHALLENGE_LINEUP_EMPTY));
                return;
            }
            // Reset hp/sp
            lineup.forEachAvatar(avatar -> {
                avatar.setCurrentHp(lineup, 10000);
                avatar.setCurrentSp(lineup, avatar.getMaxSp() / 2);
            });
            // Set technique points to full
            lineup.setMp(lineup.getMaxMp());
        }
        
        if (excel.getStageNum() >= 2) {
            // Get lineup
            PlayerLineup lineup = getPlayer().getLineupManager().getExtraLineupByType(ExtraLineupType.LINEUP_CHALLENGE_2_VALUE);
            // Set lineup
            lineup.replace(Arrays.stream(lineup2.array()).boxed().toList());
            // Make sure this lineup has avatars set
            if (lineup.getAvatars().size() == 0) {
                getPlayer().sendPacket(new PacketStartChallengeScRsp(Retcode.CHALLENGE_LINEUP_EMPTY));
                return;
            }
            // Reset hp/sp
            lineup.forEachAvatar(avatar -> {
                avatar.setCurrentHp(lineup, 10000);
                avatar.setCurrentSp(lineup, avatar.getMaxSp() / 2);
            });
            // Set technique points to full
            lineup.setMp(lineup.getMaxMp());
        }

        // Set challenge data for player
        ChallengeInstance instance = new ChallengeInstance(getPlayer(), excel);
        getPlayer().setInstance(instance);

        // Set first lineup before we enter scenes
        getPlayer().getLineupManager().setCurrentExtraLineup(instance.getCurrentExtraLineup(), false);
        
        // Enter scene
        var previousScene = getPlayer().getScene();
        boolean success = getPlayer().enterScene(excel.getMapEntranceID(), 0, false);
        if (!success) {
            // Reset lineup/instance if entering scene failed
            getPlayer().getLineupManager().setCurrentExtraLineup(0, false);
            getPlayer().setInstance(null);
            // Send error packet
            getPlayer().sendPacket(new PacketStartChallengeScRsp(Retcode.CHALLENGE_NOT_EXIST));
            return;
        }
        if (getPlayer().getScene() == previousScene) instance.reloadCurrentStageEntities();
        
        // Save start positions
        instance.getStartPos().set(getPlayer().getPos());
        instance.getStartRot().set(getPlayer().getRot());
        instance.setSavedMp(getPlayer().getCurrentLineup().getMp());
        
        // Save latest lineup/buffs
        this.lastLineup1 = lineup1;
        this.lastLineup2 = lineup2;
        this.lastFirstHalfBuff = firstHalfBuff;
        this.lastSecondHalfBuff = secondHalfBuff;
        
        // Set story buffs
        if (excel.getType() != ChallengeType.MEMORY) {
            // Keep both slots even if one is zero; omitting it shifts the other phase's buff.
            instance.addBuff(firstHalfBuff);
            instance.addBuff(secondHalfBuff);
        }

        // Send packet
        long spawnedMonsters = getPlayer().getScene() == null ? 0
                : getPlayer().getScene().getEntities().values().stream()
                        .filter(e -> e instanceof emu.lunarcore.game.scene.entity.EntityMonster).count();
        LunarCore.getLogger().info("Challenge started challenge={} entry={} plane={} floor={} group1={} monsters={}",
                challengeId, excel.getMapEntranceID(), getPlayer().getPlaneId(), getPlayer().getFloorId(),
                excel.getMazeGroupID1(), spawnedMonsters);
        getPlayer().sendPacket(new PacketStartChallengeScRsp(getPlayer(), challengeId, lineup1, lineup2));
    }
    
    public void setChallengePeakMobLineupAvatars(int groupId, Iterable<ChallengePeakMobLineupInfo> infos) {
        var group = GameData.getChallengePeakGroupExcelMap().get(groupId);
        if (group == null) {
            return;
        }
        
        // Clear avatars
        this.getChallengePeakAvatars().clear();
        
        for (var info : infos) {
            var lineup = new IntArrayList();
            
            for (int avatarId : info.getChallengeAvatarIdList()) {
                lineup.add(avatarId);
            }
            
            this.getChallengePeakAvatars().put(info.getChallengePeakId(), lineup);
        }
        
        // Update group
        this.getPlayer().sendPacket(new PacketChallengePeakGroupDataUpdateScNotify(groupId, this.getChallengePeakAvatars()));
    }
    
    public void startChallengePeak(int levelId) {
        var level = GameData.getChallengePeakExcelMap().get(levelId);
        if (level == null) {
            return;
        }
        
        var lineupAvatars = this.getChallengePeakAvatars().get(levelId);
        if (lineupAvatars == null) {
            return;
        }
        
        // Get lineup
        PlayerLineup lineup = getPlayer().getLineupManager().getExtraLineupByType(ExtraLineupType.LINEUP_CHALLENGE_VALUE);
        
        // Set lineup
        lineup.replace(lineupAvatars);
        
        // Make sure this lineup has avatars set
        if (lineup.getAvatars().size() == 0) {
            return;
        }
        
        // Reset hp/sp
        lineup.forEachAvatar(avatar -> {
            avatar.setCurrentHp(lineup, 10000);
            avatar.setCurrentSp(lineup, avatar.getMaxSp() / 2);
        });
        
        // Set technique points to full
        lineup.setMp(lineup.getMaxMp());
        
        // Set first lineup before we enter scenes
        getPlayer().getLineupManager().setCurrentExtraLineup(ExtraLineupType.LINEUP_CHALLENGE_VALUE, false);
        
        // TODO
    }
    
    public synchronized void addHistory(int challengeId, int stars, int score, boolean createExtraData) {
        // A completed zero-star run can still have an earned PF score or clear record.
        if (stars < 0 || score < 0) return;
        
        // Get history info
        var info = this.getHistory().computeIfAbsent(challengeId, id -> new ChallengeHistory(getPlayer(), id));
        var excel = GameData.getChallengeExcelMap().get(challengeId);
        if (excel != null) info.setGroupId(excel.getGroupID());
        
        // Create extra data
        if (createExtraData) {
            info.getExtraData(); // Temporary solution TODO
        }

        // Set
        info.setStars(stars);
        info.setScore(Math.max(info.getScore(), score));
        info.save();
    }

    /** Compatible additive AS record: update a whole run's node pair only when its total improves. */
    public synchronized void addBossHistory(ChallengeInstance instance) {
        addScoredHistory(instance);
    }

    /** PF uses the same native split-score fields without the AS stage-info union. */
    public synchronized void addStoryHistory(ChallengeInstance instance) {
        addScoredHistory(instance);
    }

    private void addScoredHistory(ChallengeInstance instance) {
        if (!instance.isWin()) return;
        int id = instance.getChallengeId();
        var history = getHistory().computeIfAbsent(id, key -> new ChallengeHistory(getPlayer(), key));
        history.setGroupId(instance.getExcel().getGroupID());
        history.setStars(instance.getStars());
        if (instance.getTotalScore() >= history.getScore()) {
            history.setScore(instance.getTotalScore());
            var extra = history.getExtraData();
            extra.setScore1(instance.getScoreStage1());
            extra.setScore2(instance.getScoreStage2());
            extra.setBuff1(instance.getBuffs() != null && instance.getBuffs().size() > 0 ? instance.getBuffs().getInt(0) : 0);
            extra.setBuff2(instance.getBuffs() != null && instance.getBuffs().size() > 1 ? instance.getBuffs().getInt(1) : 0);
            extra.setCompleted(true);
        }
        history.save();
    }
    
    public synchronized List<TakenChallengeRewardInfo> takeRewards(int groupId) {
        // Get excels
        var challengeGroup = GameData.getChallengeGroupExcelMap().get(groupId);
        if (challengeGroup == null) return null;
        
        var challengeRewardLine = GameDepot.getChallengeRewardLines().get(challengeGroup.getRewardLineGroupID());
        if (challengeRewardLine == null) return null;
        
        // Get total stars
        int totalStars = 0;
        // Current resource membership is authoritative. This also reads old groupId=0
        // documents without migrating them or counting foreign/orphan history entries.
        for (var challengeExcel : GameData.getChallengeExcelMap().values()) {
            if (challengeExcel.getGroupID() != groupId) continue;
            var history = this.getHistory().get(challengeExcel.getId());
            if (history != null) totalStars += history.getTotalStars();
        }
        
        // Rewards
        List<TakenChallengeRewardInfo> rewardInfos = new ArrayList<>();
        ItemParamMap rewardItems = new ItemParamMap();
        var eligible = new TreeMap<Integer, RewardExcel>();
        var taken = this.getTakenRewards().get(groupId);
        
        // Get challenge rewards
        for (var challengeReward : challengeRewardLine) {
            int starCount = challengeReward.getStarCount();
            if (starCount < 0 || starCount >= Long.SIZE) {
                LunarCore.getLogger().error("Invalid challenge reward threshold group={} stars={}", groupId, starCount);
                return null;
            }
            // Check if we have enough stars to take this reward
            if (totalStars < challengeReward.getStarCount()) {
                continue;
            }
            
            // Check if reward has been taken
            if (taken != null && taken.hasTakenReward(starCount)) {
                continue;
            }
            
            // Get reward excel
            var rewardExcel = GameData.getRewardExcelMap().get(challengeReward.getRewardID());
            if (rewardExcel == null || rewardExcel.getRewards() == null || rewardExcel.getRewards().isEmpty()) {
                LunarCore.getLogger().warn("Challenge reward unavailable group={} stars={} reward={}",
                        groupId, starCount, challengeReward.getRewardID());
                return null;
            }
            var previous = eligible.putIfAbsent(starCount, rewardExcel);
            if (previous != null) {
                if (previous.getId() != rewardExcel.getId()) {
                    LunarCore.getLogger().error("Conflicting challenge rewards group={} stars={}", groupId, starCount);
                    return null;
                }
                continue;
            }
            for (var entry : rewardExcel.getRewards().int2IntEntrySet()) {
                var item = GameData.getItemExcelMap().get(entry.getIntKey());
                if (entry.getIntValue() <= 0 || item == null || item.getItemMainType() == null
                        || item.getItemMainType() == ItemMainType.Unknown) {
                    LunarCore.getLogger().warn("Challenge reward item unavailable group={} reward={} item={}",
                            groupId, rewardExcel.getId(), entry.getIntKey());
                    return null;
                }
            }
        }

        // Build the entire eligible payload before persisting any claim marker.
        for (var entry : eligible.entrySet()) {
            int starCount = entry.getKey();
            var rewardExcel = entry.getValue();
            
            // Add rewards
            var proto = TakenChallengeRewardInfo.newInstance()
                    .setStarCount(starCount);
            
            // Create item param protos
            for (var item : rewardExcel.getRewards().int2IntEntrySet()) {
                Item itemProto = Item.newInstance()
                        .setItemId(item.getIntKey())
                        .setNum(item.getIntValue());
                
                proto.getMutableRewardList().addItemList(itemProto);
            }

            rewardInfos.add(proto);
            
            // Add to reward item param map
            for (var item : rewardExcel.getRewards().int2IntEntrySet()) {
                int id = item.getIntKey();
                long amount = (long) rewardItems.get(id) + item.getIntValue();
                if (amount > Integer.MAX_VALUE) {
                    LunarCore.getLogger().warn("Challenge reward item total exceeds int32 group={} item={}", groupId, id);
                    return null;
                }
                rewardItems.put(id, (int) amount);
            }
        }

        if (rewardInfos.isEmpty()) return rewardInfos;
        var reward = this.getTakenRewards().computeIfAbsent(groupId, x -> new ChallengeGroupReward(getPlayer(), groupId));
        // Keep the existing claim-before-grant ordering; save the entire batch once.
        // Inventory and claim documents do not share a database transaction.
        reward.setTakenRewards(eligible.keySet());
        // Add items to inventory
        getPlayer().getInventory().addItems(rewardItems);
        // Virtual currencies live on Player, unlike the separately saved material items.
        getPlayer().save();
        
        // Return reward infos
        return rewardInfos;
    }
    
    public void loadFromDatabase() {
        // Load challenge history
        Stream<ChallengeHistory> stream = LunarCore.getGameDatabase().getObjects(ChallengeHistory.class, "ownerUid", getPlayer().getUid());

        stream.forEach(info -> {
            this.getHistory().put(info.getChallengeId(), info);
        });
        
        // Load challenge rewards
        Stream<ChallengeGroupReward> stream2 = LunarCore.getGameDatabase().getObjects(ChallengeGroupReward.class, "ownerUid", getPlayer().getUid());

        stream2.forEach(info -> {
            this.getTakenRewards().put(info.getGroupId(), info);
        });
    }
}
