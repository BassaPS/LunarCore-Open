package emu.lunarcore.game.activity;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.AvatarDemoExcel;
import emu.lunarcore.data.excel.QuestExcel;
import emu.lunarcore.data.excel.RewardExcel;
import emu.lunarcore.data.resource.ExcelMap;
import emu.lunarcore.data.resource.GameResource;
import emu.lunarcore.data.resource.ResourceType;
import emu.lunarcore.game.gridfight.GridFightCatalog;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.player.BasePlayerManager;
import emu.lunarcore.game.player.Player;
import it.unimi.dsi.fastutil.ints.IntSet;

/** Manages DailyActive, Quest completion/rewards, and TrialActivity completion/rewards with strict claim guards. */
public final class ActivityManager extends BasePlayerManager {
    private static final ExcelMap<DailyActiveEntry> dailyActiveEntryMap = new ExcelMap<>();
    public static final List<Integer> DAILY_QUEST_IDS = List.of(2100003, 2100102, 2100112, 2100115, 2100119, 2100129);
    // Projection-only prerequisite quests must never become claimable without real completion.
    private static final IntSet PEAK_PROJECTION_ONLY = IntSet.of(2200506, 2200503, 2200504, 2200505, 4080203);

    @ResourceType(name = {"DailyActiveConfig.json"}, gameDataClass = ActivityManager.class)
    public static final class DailyActiveEntry extends GameResource {
        public int WorldLevel;
        public int Level;
        public int DailyActivePoint;
        public int DailyActiveReward;
        @Override public int getId() { return WorldLevel * 100 + Level; }
    }

    public record QuestClaimResult(List<Integer> claimedIds, List<GameItem> rewards) {}
    public record OptionalQuestClaimResult(int retcode, int questId, List<GameItem> rewards) {}
    public record TrialRewardResult(boolean success, List<GameItem> rewards) {}
    public record ApRewardResult(boolean success, List<GameItem> rewards) {}
    public record AllApRewardResult(List<Integer> claimedLevels, List<GameItem> rewards) {}

    private final ActivityProgress progress;

    public ActivityManager(Player player, ActivityProgress progress) {
        super(player);
        this.progress = progress;
        this.progress.normalize();
    }

    public ActivityProgress getProgress() {
        return progress;
    }

    public synchronized void ensureDailyReset() {
        String today = LocalDate.now(ZoneOffset.UTC).toString();
        if (!today.equals(progress.dailyResetDay)) {
            progress.dailyResetDay = today;
            progress.dailyActivePoint = 0;
            progress.claimedDailyActiveLevels.clear();
            getPlayer().save();
        }
    }

    public synchronized int getDailyActivePoint() {
        ensureDailyReset();
        return progress.dailyActivePoint;
    }

    public synchronized boolean isDailyLevelClaimed(int level) {
        ensureDailyReset();
        return progress.claimedDailyActiveLevels.contains(level);
    }

    public synchronized void addDailyActivePoint(int delta) {
        if (delta <= 0) return;
        ensureDailyReset();
        int next = Math.min(500, Math.addExact(progress.dailyActivePoint, delta));
        if (next != progress.dailyActivePoint) {
            progress.dailyActivePoint = next;
            getPlayer().save();
        }
    }

    /** Adds Daily Active Points (capped at 500/day) and pushes DailyActiveInfoNotify immediately when changed. */
    public synchronized int addDailyActivePointAndNotify(int delta) {
        if (delta <= 0) return getDailyActivePoint();
        ensureDailyReset();
        int prev = progress.dailyActivePoint;
        int next = Math.min(500, Math.addExact(prev, delta));
        if (next != prev) {
            progress.dailyActivePoint = next;
            getPlayer().save();
            var notify = new emu.lunarcore.server.packet.BasePacket(emu.lunarcore.server.packet.CmdId.DailyActiveInfoNotify);
            notify.setData(emu.lunarcore.server.packet.NativeActivity4752.encodeDailyActiveInfoNotify(getPlayer()));
            getPlayer().sendPacket(notify);
        }
        return next;
    }

    /** Awards +100 AP for daily login once per UTC day without altering existing non-zero progress. */
    public synchronized void onDailyLogin() {
        ensureDailyReset();
        if (progress.dailyActivePoint == 0) {
            addDailyActivePointAndNotify(100);
        }
    }

    public synchronized ApRewardResult takeApReward(int level) {
        ensureDailyReset();
        if (level < 1 || level > 5) return new ApRewardResult(false, List.of());
        if (progress.claimedDailyActiveLevels.contains(level)) return new ApRewardResult(false, List.of());
        DailyActiveEntry config = findDailyConfig(getPlayer().getWorldLevel(), level);
        int requiredPoints = config != null ? config.DailyActivePoint : level * 100;
        if (progress.dailyActivePoint < requiredPoints) return new ApRewardResult(false, List.of());

        List<GameItem> granted = List.of();
        if (config != null && config.DailyActiveReward > 0) {
            RewardExcel reward = GameData.getRewardExcelMap().get(config.DailyActiveReward);
            if (reward != null && reward.getRewards() != null) {
                granted = getPlayer().getInventory().addItems(reward.getRewards(), true);
            }
        }
        progress.claimedDailyActiveLevels.add(level);
        getPlayer().save();
        return new ApRewardResult(true, granted);
    }

    public synchronized AllApRewardResult takeAllApRewards() {
        ensureDailyReset();
        var claimedLevels = new ArrayList<Integer>();
        var rewards = new ArrayList<GameItem>();
        for (int level = 1; level <= 5; level++) {
            if (progress.claimedDailyActiveLevels.contains(level)) continue;
            DailyActiveEntry config = findDailyConfig(getPlayer().getWorldLevel(), level);
            int requiredPoints = config != null ? config.DailyActivePoint : level * 100;
            if (progress.dailyActivePoint < requiredPoints) continue;
            if (config != null && config.DailyActiveReward > 0) {
                RewardExcel reward = GameData.getRewardExcelMap().get(config.DailyActiveReward);
                if (reward != null && reward.getRewards() != null) {
                    rewards.addAll(getPlayer().getInventory().addItems(reward.getRewards(), true));
                }
            }
            progress.claimedDailyActiveLevels.add(level);
            claimedLevels.add(level);
        }
        if (!claimedLevels.isEmpty()) {
            getPlayer().save();
        }
        return new AllApRewardResult(claimedLevels, rewards);
    }

    public synchronized boolean finishQuest(int questId) {
        if (questId <= 0) return false;
        QuestExcel excel = GameData.getQuestExcelMap().get(questId);
        if (excel == null) return false;
        if (progress.claimedQuestRewardIds.contains(questId)) return true;

        boolean changed = progress.finishedQuestIds.add(questId);
        if (DAILY_QUEST_IDS.contains(questId) || excel.getQuestType() == 2) {
            ensureDailyReset();
            int next = Math.min(500, progress.dailyActivePoint + 100);
            if (next != progress.dailyActivePoint) {
                progress.dailyActivePoint = next;
                changed = true;
            }
        }
        // Preserve existing Cycle quest immediate reward behavior while preventing duplicates.
        if (excel.getQuestType() == 3 && progress.claimedQuestRewardIds.add(questId)) {
            RewardExcel reward = GameData.getRewardExcelMap().get(excel.getRewardID());
            if (reward != null && reward.getRewards() != null) {
                getPlayer().getInventory().addItems(reward.getRewards(), true);
            }
            changed = true;
        }
        if (changed) {
            getPlayer().save();
        }
        return true;
    }

    public synchronized QuestClaimResult takeQuestRewards(List<Integer> requestedIds) {
        if (requestedIds == null || requestedIds.isEmpty()) {
            return new QuestClaimResult(List.of(), List.of());
        }
        var claimed = new ArrayList<Integer>();
        var rewards = new ArrayList<GameItem>();
        var seen = new HashSet<Integer>();
        for (int questId : requestedIds) {
            if (questId <= 0 || !seen.add(questId)) continue;
            // Strict guard: only genuinely completed quests (never projection-only unlocks) can be claimed.
            if (!progress.finishedQuestIds.contains(questId)) continue;
            if (progress.claimedQuestRewardIds.contains(questId)) continue;
            if (PEAK_PROJECTION_ONLY.contains(questId)) continue;
            try {
                if (GridFightCatalog.get().tutorialUnlockQuests.contains(questId)) continue;
            } catch (RuntimeException ignored) {}

            QuestExcel excel = GameData.getQuestExcelMap().get(questId);
            if (excel == null) continue;
            if (excel.getRewardID() > 0) {
                RewardExcel reward = GameData.getRewardExcelMap().get(excel.getRewardID());
                if (reward != null && reward.getRewards() != null) {
                    rewards.addAll(getPlayer().getInventory().addItems(reward.getRewards(), true));
                }
            }
            progress.claimedQuestRewardIds.add(questId);
            claimed.add(questId);
        }
        if (!claimed.isEmpty()) {
            getPlayer().save();
        }
        return new QuestClaimResult(claimed, rewards);
    }

    public synchronized OptionalQuestClaimResult takeQuestOptionalReward(int questId, int optionalRewardIdOrIndex) {
        if (questId <= 0) return new OptionalQuestClaimResult(1, questId, List.of());
        // Strict completion & single-claim guards matching takeQuestRewards
        if (!progress.finishedQuestIds.contains(questId)) return new OptionalQuestClaimResult(1, questId, List.of());
        if (progress.claimedQuestRewardIds.contains(questId)) return new OptionalQuestClaimResult(1, questId, List.of());
        if (PEAK_PROJECTION_ONLY.contains(questId)) return new OptionalQuestClaimResult(1, questId, List.of());
        try {
            if (GridFightCatalog.get().tutorialUnlockQuests.contains(questId)) {
                return new OptionalQuestClaimResult(1, questId, List.of());
            }
        } catch (RuntimeException ignored) {}

        QuestExcel excel = GameData.getQuestExcelMap().get(questId);
        Integer giftItemId = emu.lunarcore.game.misc.PrioritySGameData.get().optionalQuestGiftItem().get(questId);
        if (excel == null && giftItemId == null) {
            return new OptionalQuestClaimResult(1, questId, List.of());
        }

        List<GameItem> granted = new ArrayList<>();
        boolean resolved = false;
        if (giftItemId != null && giftItemId > 0) {
            var giftItem = GameData.getItemExcelMap().get(giftItemId);
            int useDataId = (giftItem != null && giftItem.getUseDataID() > 0) ? giftItem.getUseDataID() : giftItemId;
            var useExcel = GameData.getItemUseExcelMap().get(useDataId);
            if (useExcel != null && useExcel.getUseParam() != null && !useExcel.getUseParam().isEmpty()) {
                    var params = useExcel.getUseParam();
                    int chosenRewardId = 0;
                    if (params.contains(optionalRewardIdOrIndex)) {
                        chosenRewardId = optionalRewardIdOrIndex;
                    } else if (optionalRewardIdOrIndex >= 0 && optionalRewardIdOrIndex < params.size()) {
                        chosenRewardId = params.getInt(optionalRewardIdOrIndex);
                    } else if (optionalRewardIdOrIndex >= 1 && optionalRewardIdOrIndex <= params.size()) {
                        chosenRewardId = params.getInt(optionalRewardIdOrIndex - 1);
                    } else {
                        return new OptionalQuestClaimResult(1, questId, List.of());
                    }
                    RewardExcel chosen = GameData.getRewardExcelMap().get(chosenRewardId);
                    if (chosen != null && chosen.getRewards() != null) {
                        granted.addAll(getPlayer().getInventory().addItems(chosen.getRewards(), true));
                        resolved = true;
                    } else {
                        var chosenItem = GameData.getItemExcelMap().get(chosenRewardId);
                        if (chosenItem != null) {
                            var gi = new GameItem(chosenItem, 1);
                            getPlayer().getInventory().addItems(List.of(gi));
                            granted.add(gi);
                            resolved = true;
                        }
                    }
                }
            if (!resolved && giftItem != null) {
                var gi = new GameItem(giftItem, 1);
                getPlayer().getInventory().addItems(List.of(gi));
                granted.add(gi);
                resolved = true;
            }
        }
        if (!resolved && excel != null && excel.getRewardID() > 0) {
            RewardExcel reward = GameData.getRewardExcelMap().get(excel.getRewardID());
            if (reward != null && reward.getRewards() != null) {
                granted.addAll(getPlayer().getInventory().addItems(reward.getRewards(), true));
            }
        }

        progress.claimedQuestRewardIds.add(questId);
        getPlayer().save();
        return new OptionalQuestClaimResult(0, questId, granted);
    }

    public synchronized void markTrialCleared(int stageId) {
        if (stageId <= 0) return;
        if (!GameData.getAvatarDemoExcelMap().containsKey(stageId)) return;
        if (progress.clearedTrialStageIds.add(stageId)) {
            getPlayer().save();
        }
    }

    public synchronized TrialRewardResult takeTrialReward(int stageId) {
        if (stageId <= 0) return new TrialRewardResult(false, List.of());
        AvatarDemoExcel excel = GameData.getAvatarDemoExcelMap().get(stageId);
        if (excel == null) return new TrialRewardResult(false, List.of());
        if (!progress.clearedTrialStageIds.contains(stageId)) return new TrialRewardResult(false, List.of());
        if (progress.claimedTrialRewardStageIds.contains(stageId)) return new TrialRewardResult(false, List.of());

        List<GameItem> granted = List.of();
        if (excel.getRewardID() > 0) {
            RewardExcel reward = GameData.getRewardExcelMap().get(excel.getRewardID());
            if (reward != null && reward.getRewards() != null) {
                granted = getPlayer().getInventory().addItems(reward.getRewards(), true);
            }
        }
        progress.claimedTrialRewardStageIds.add(stageId);
        getPlayer().save();
        return new TrialRewardResult(true, granted);
    }

    public static DailyActiveEntry findDailyConfig(int worldLevel, int level) {
        DailyActiveEntry exact = dailyActiveEntryMap.get(worldLevel * 100 + level);
        if (exact != null) return exact;
        return dailyActiveEntryMap.get(level); // WorldLevel 0 fallback
    }

    public static int dailyActiveConfigCount() {
        return dailyActiveEntryMap.size();
    }

    // ---- Login Bonus Events (巡星の礼 / 天外漫遊) ----

    public record LoginStatus(int id, int loginDays, Set<Integer> claimedDays) {}
    public record LoginClaimResult(int retcode, int id, int takeDay, List<GameItem> rewards) {}

    public synchronized List<LoginStatus> getLoginActivities() {
        progress.normalize();
        String today = LocalDate.now(ZoneOffset.UTC).toString();
        boolean changed = false;
        List<LoginStatus> out = new ArrayList<>();
        for (var entry : ActivityEventGameData.get().loginEvents().values()) {
            int maxDays = Math.max(1, entry.rewardIds().size());
            String last = progress.loginLastDay.getOrDefault(entry.id(), "");
            int days = progress.loginDays.getOrDefault(entry.id(), 0);
            if (!today.equals(last) && days < maxDays) {
                days++;
                progress.loginDays.put(entry.id(), days);
                progress.loginLastDay.put(entry.id(), today);
                changed = true;
            }
            Set<Integer> claimed = progress.claimedLoginDays.getOrDefault(entry.id(), Set.of());
            out.add(new LoginStatus(entry.id(), days, claimed));
        }
        if (changed) getPlayer().save();
        return out;
    }

    public synchronized LoginClaimResult takeLoginActivityReward(int id, int takeDay) {
        progress.normalize();
        var entry = ActivityEventGameData.get().loginEvents().get(id);
        if (entry == null) return new LoginClaimResult(1, id, takeDay, List.of());
        // Ensure today's login is counted
        getLoginActivities();
        int availableDays = progress.loginDays.getOrDefault(id, 0);
        // Client sends 0-based or 1-based day index; support 0..size-1 and 1..size safely
        int idx = takeDay;
        if (idx >= entry.rewardIds().size() && takeDay >= 1 && takeDay <= entry.rewardIds().size()) {
            idx = takeDay - 1;
        }
        if (idx < 0 || idx >= entry.rewardIds().size() || (idx + 1) > availableDays) {
            return new LoginClaimResult(1, id, takeDay, List.of());
        }
        Set<Integer> claimed = progress.claimedLoginDays.computeIfAbsent(id, k -> new LinkedHashSet<>());
        if (claimed.contains(takeDay)) {
            return new LoginClaimResult(1, id, takeDay, List.of());
        }
        List<GameItem> granted = List.of();
        int rewardId = entry.rewardIds().get(idx);
        if (rewardId > 0) {
            RewardExcel reward = GameData.getRewardExcelMap().get(rewardId);
            if (reward != null && reward.getRewards() != null) {
                granted = getPlayer().getInventory().addItems(reward.getRewards(), true);
            }
        }
        claimed.add(takeDay);
        getPlayer().save();
        return new LoginClaimResult(0, id, takeDay, granted);
    }

    // ---- Regular 2x Drop Events (花が育む繁生 / 次元界分裂 / 世を満たす異器) ----

    public record MultipleDropStatus(int id, int remaining, int total) {}

    public synchronized void ensureMultipleDropDailyReset() {
        progress.normalize();
        String today = LocalDate.now(ZoneOffset.UTC).toString();
        if (!today.equals(progress.multipleDropResetDay)) {
            progress.multipleDropResetDay = today;
            for (var entry : ActivityEventGameData.get().multipleDrops().values()) {
                if (entry.dailyReset()) {
                    progress.multipleDropUsed.put(entry.id(), 0);
                }
            }
            getPlayer().save();
        }
    }

    public synchronized List<MultipleDropStatus> getMultipleDropStatuses() {
        ensureMultipleDropDailyReset();
        List<MultipleDropStatus> out = new ArrayList<>();
        for (var entry : ActivityEventGameData.get().multipleDrops().values()) {
            int used = progress.multipleDropUsed.getOrDefault(entry.id(), 0);
            int rem = Math.max(0, entry.countValue() - used);
            out.add(new MultipleDropStatus(entry.id(), rem, entry.countValue()));
        }
        return out;
    }

    /** Consumes up to `requestedRolls` 2x drop charges matching `farmType` (COCOON/COCOON3/RELIC/ROGUE). */
    public synchronized int consumeMultipleDropForFarm(String farmType, int requestedRolls) {
        if (farmType == null || farmType.isEmpty() || requestedRolls <= 0) return 0;
        ensureMultipleDropDailyReset();
        String upper = farmType.toUpperCase(Locale.ROOT);
        for (var entry : ActivityEventGameData.get().multipleDrops().values()) {
            boolean matches = entry.farmTypes().stream().anyMatch(t -> t.equalsIgnoreCase(upper));
            if (!matches) continue;
            int used = progress.multipleDropUsed.getOrDefault(entry.id(), 0);
            int rem = Math.max(0, entry.countValue() - used);
            if (rem <= 0) continue;
            int take = Math.min(rem, requestedRolls);
            progress.multipleDropUsed.put(entry.id(), used + take);
            getPlayer().save();
            return take;
        }
        return 0;
    }

    // ---- Combat Challenge Events (FightActivity / FeverTime / FantasticStory / RogueEndless / MaterialSubmit) ----

    public synchronized emu.lunarcore.game.battle.Battle startEventStageBattle(
            int stageId, List<Integer> avatarIds, List<Integer> buffIds, Runnable onWin) {
        if (getPlayer().isInBattle()) return null;
        var stage = GameData.getStageExcelMap().get(stageId);
        if (stage == null && GameData.getStageExcelMap().size() > 0) {
            stage = GameData.getStageExcelMap().iterator().next();
        }
        if (stage == null) return null;
        var battle = new emu.lunarcore.game.battle.Battle(getPlayer(), getPlayer().getCurrentLineup(), stage);
        if (avatarIds != null && !avatarIds.isEmpty()) {
            List<emu.lunarcore.game.avatar.GameAvatar> resolved = new ArrayList<>();
            for (int aid : avatarIds) {
                var owned = getPlayer().getAvatarById(aid);
                if (owned != null) {
                    resolved.add(owned);
                } else {
                    var trial = getPlayer().getTrialManager().createTrialAvatar(aid);
                    if (trial != null) resolved.add(trial);
                }
            }
            if (!resolved.isEmpty()) battle.setOverrideAvatars(resolved);
        }
        if (buffIds != null) {
            for (int bid : buffIds) {
                if (bid > 0) battle.addBuff(bid);
            }
        }
        battle.setOnFinish(b -> {
            if (b.getResult() == emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus.BATTLE_END_WIN && onWin != null) {
                onWin.run();
            }
        });
        getPlayer().setBattle(battle);
        return battle;
    }

    public synchronized List<GameItem> takeFightActivityReward(int groupId, int difficulty) {
        progress.normalize();
        int cleared = progress.fightClearedDifficulty.getOrDefault(groupId, 0);
        if (cleared < difficulty) return null;
        var claimed = progress.fightClaimedRewards.computeIfAbsent(groupId, k -> new LinkedHashSet<>());
        if (!claimed.add(difficulty)) return null;
        List<GameItem> rewards = new ArrayList<>();
        var jade = GameData.getItemExcelMap().get(emu.lunarcore.GameConstants.MATERIAL_HCOIN_ID);
        if (jade != null) {
            var gi = new GameItem(jade, 30);
            rewards.add(gi);
            getPlayer().getInventory().addItems(rewards);
        }
        getPlayer().save();
        return rewards;
    }

    public synchronized List<GameItem> takeRogueEndlessPointReward(int level) {
        progress.normalize();
        var entry = ActivityEventGameData.get().rogueEndlessRewards().get(level);
        if (entry == null || progress.rogueEndlessPoints < entry.requiredPoints()) return null;
        if (!progress.rogueEndlessClaimedLevels.add(level)) return null;
        List<GameItem> granted = List.of();
        if (entry.rewardId() > 0) {
            var r = GameData.getRewardExcelMap().get(entry.rewardId());
            if (r != null && r.getRewards() != null) {
                granted = getPlayer().getInventory().addItems(r.getRewards(), true);
            }
        }
        getPlayer().save();
        return granted;
    }

    public synchronized List<GameItem> takeRogueEndlessAllBonusRewards() {
        progress.normalize();
        List<GameItem> all = new ArrayList<>();
        for (var entry : ActivityEventGameData.get().rogueEndlessRewards().values()) {
            if (progress.rogueEndlessPoints >= entry.requiredPoints() && progress.rogueEndlessClaimedLevels.add(entry.level())) {
                if (entry.rewardId() > 0) {
                    var r = GameData.getRewardExcelMap().get(entry.rewardId());
                    if (r != null && r.getRewards() != null) {
                        all.addAll(getPlayer().getInventory().addItems(r.getRewards(), true));
                    }
                }
            }
        }
        if (!all.isEmpty()) getPlayer().save();
        return all;
    }

    public synchronized boolean submitMaterialActivity(int id) {
        progress.normalize();
        if (id <= 0) return false;
        progress.materialSubmittedIds.add(id);
        getPlayer().save();
        return true;
    }

    public synchronized List<GameItem> takeMaterialSubmitReward(int id) {
        progress.normalize();
        if (!progress.materialSubmittedIds.contains(id)) return null;
        if (!progress.materialClaimedIds.add(id)) return null;
        List<GameItem> rewards = new ArrayList<>();
        var jade = GameData.getItemExcelMap().get(emu.lunarcore.GameConstants.MATERIAL_HCOIN_ID);
        if (jade != null) {
            var gi = new GameItem(jade, 30);
            rewards.add(gi);
            getPlayer().getInventory().addItems(rewards);
        }
        getPlayer().save();
        return rewards;
    }
}
