package emu.lunarcore.game.prioritya;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

import emu.lunarcore.GameConstants;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.player.PlayerGender;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.player.BasePlayerManager;
import emu.lunarcore.game.player.Player;

/**
 * Core manager for Priority A (v70) systems with strict input validation,
 * atomic currency/item deduction, single-claim guards, and zero corruption of existing systems.
 */
public final class PriorityAManager extends BasePlayerManager {
    private static final int BP_MAX_LEVEL = 70;
    private static final int BP_LEVEL_JADE_COST = 150;
    private static final int ASSIST_DAILY_CREDIT_CAP = 10000;
    private static final int MAX_BLACKLIST = 50;
    private static final int MAX_MARKED_EMOJIS = 100;

    private final PriorityAProgress progress;
    private final Random rng = new Random();

    public PriorityAManager(Player player, PriorityAProgress progress) {
        super(player);
        this.progress = progress;
        this.progress.normalize();
    }

    public synchronized PriorityAProgress getProgress() {
        progress.normalize();
        return progress;
    }

    // ==================== Story / Talk / Raid / Pam ====================

    public synchronized int syncTask(String key) {
        progress.normalize();
        if (key == null || key.isBlank() || key.length() > 128) return 1;
        if (progress.getSyncedTaskKeys().add(key)) {
            getPlayer().save();
        }
        return 0;
    }

    public record TalkRewardResult(int retcode, int talkEventId, List<GameItem> rewards) {}

    public synchronized TalkRewardResult takeTalkEventReward(int talkEventId) {
        progress.normalize();
        var entry = PriorityAGameData.get().talkRewards().get(talkEventId);
        if (entry == null) return new TalkRewardResult(1, talkEventId, List.of());
        if (progress.getTakenTalkEventRewardIds().contains(talkEventId)) {
            return new TalkRewardResult(1, talkEventId, List.of());
        }
        List<GameItem> granted = grantRewardId(entry.rewardId());
        progress.getTakenTalkEventRewardIds().add(talkEventId);
        getPlayer().save();
        return new TalkRewardResult(0, talkEventId, granted);
    }

    public synchronized PriorityAProgress.SaveRaidState getSaveRaid(int raidId, int worldLevel) {
        progress.normalize();
        if (raidId <= 0) return null;
        String key = raidId + ":" + worldLevel;
        var existing = progress.getSavedRaids().get(key);
        if (existing != null) return existing;
        var st = new PriorityAProgress.SaveRaidState();
        st.setRaidId(raidId);
        st.setWorldLevel(worldLevel);
        st.setSaveData(false);
        return st;
    }

    public record ChallengeRaidRewardResult(int retcode, int rewardId, List<GameItem> rewards) {}

    public synchronized void markChallengeRaidCleared(int challengeRaidId) {
        progress.normalize();
        if (challengeRaidId > 0 && progress.getClearedChallengeRaidIds().add(challengeRaidId)) {
            getPlayer().save();
        }
    }

    public synchronized ChallengeRaidRewardResult takeChallengeRaidReward(int rewardId) {
        progress.normalize();
        if (rewardId <= 0) return new ChallengeRaidRewardResult(1, rewardId, List.of());
        // Require either a known ChallengeRaid or explicit clearance, and never double-claim!
        var data = PriorityAGameData.get();
        boolean known = data.challengeRaids().containsKey(rewardId) || progress.getClearedChallengeRaidIds().contains(rewardId);
        if (!known || progress.getClaimedChallengeRaidIds().contains(rewardId)) {
            return new ChallengeRaidRewardResult(1, rewardId, List.of());
        }
        List<GameItem> granted = grantRewardId(rewardId);
        if (granted.isEmpty()) {
            var jade = GameData.getItemExcelMap().get(GameConstants.MATERIAL_HCOIN_ID);
            if (jade != null) {
                var gi = new GameItem(jade, 30);
                getPlayer().getInventory().addItems(List.of(gi));
                granted = List.of(gi);
            }
        }
        progress.getClaimedChallengeRaidIds().add(rewardId);
        getPlayer().save();
        return new ChallengeRaidRewardResult(0, rewardId, granted);
    }

    public synchronized int expirePamMission(int missionId) {
        progress.normalize();
        if (missionId <= 0) return 1;
        progress.getExpiredPamMissionIds().add(missionId);
        getPlayer().save();
        return 0;
    }

    public synchronized List<Integer> getRaidCollectionClearedIds() {
        progress.normalize();
        return new ArrayList<>(progress.getClearedRaidCollectionIds());
    }

    public synchronized int enterNextCollectionRaid(int raidId, int worldLevel) {
        progress.normalize();
        if (raidId <= 0 || !PriorityAGameData.get().validRaidIds().contains(raidId)) return 1;
        String key = raidId + ":" + worldLevel;
        var st = new PriorityAProgress.SaveRaidState();
        st.setRaidId(raidId);
        st.setWorldLevel(worldLevel);
        st.setSaveData(true);
        progress.getSavedRaids().put(key, st);
        progress.getClearedRaidCollectionIds().add(raidId);
        getPlayer().save();
        return 0;
    }

    // ==================== TrainVisitor (Astral Express Visitors) ====================

    public record VisitorFinishResult(int retcode, int visitorId, List<GameItem> rewards) {}

    public synchronized VisitorFinishResult finishTrainVisitorBehavior(int visitorId) {
        progress.normalize();
        if (!PriorityAGameData.get().trainVisitors().containsKey(visitorId)) {
            return new VisitorFinishResult(1, visitorId, List.of());
        }
        List<GameItem> granted = List.of();
        if (progress.getFinishedVisitorIds().add(visitorId)) {
            var jade = GameData.getItemExcelMap().get(GameConstants.MATERIAL_HCOIN_ID);
            if (jade != null) {
                var gi = new GameItem(jade, 10);
                getPlayer().getInventory().addItems(List.of(gi));
                granted = List.of(gi);
            }
            getPlayer().save();
        }
        return new VisitorFinishResult(0, visitorId, granted);
    }

    public synchronized int takeTrainVisitorBehaviorReward(int visitorId) {
        progress.normalize();
        if (!PriorityAGameData.get().trainVisitors().containsKey(visitorId)) return 1;
        if (!progress.getFinishedVisitorIds().contains(visitorId)) return 1;
        if (!progress.getClaimedVisitorBehaviorIds().add(visitorId)) return 1;
        var jade = GameData.getItemExcelMap().get(GameConstants.MATERIAL_HCOIN_ID);
        if (jade != null) {
            getPlayer().getInventory().addItems(List.of(new GameItem(jade, 10)));
        }
        getPlayer().save();
        return 0;
    }

    // ==================== RollShop (Golden Capsule Machine) ====================

    public record RollShopInfo(int rollShopId, int rollCount, List<Integer> claimedGroups) {}
    public record RollShopGachaResult(int retcode, int rollShopId, int groupType, int rollCount, List<GameItem> rewards) {}
    public record RollShopRewardResult(int retcode, int rollShopId, int groupType, List<GameItem> rewards) {}

    public synchronized RollShopInfo getRollShopInfo(int rollShopId) {
        progress.normalize();
        int count = progress.getRollShopCounts().getOrDefault(rollShopId, 0);
        List<Integer> claimed = new ArrayList<>(progress.getRollShopClaimedRewardGroups().getOrDefault(rollShopId, Set.of()));
        return new RollShopInfo(rollShopId, count, claimed);
    }

    public synchronized RollShopGachaResult doGachaInRollShop(int rollShopId, int gachaCount) {
        progress.normalize();
        var data = PriorityAGameData.get();
        var shop = data.rollShops().get(rollShopId);
        if (shop == null || gachaCount < 1 || gachaCount > 10) {
            return new RollShopGachaResult(1, rollShopId, 0, 0, List.of());
        }
        int totalCost = Math.multiplyExact(shop.costItemNum(), gachaCount);
        var mat = getPlayer().getInventory().getMaterialByItemId(shop.costItemId());
        if (mat == null || mat.getCount() < totalCost) {
            return new RollShopGachaResult(1, rollShopId, 0, progress.getRollShopCounts().getOrDefault(rollShopId, 0), List.of());
        }
        if (!getPlayer().getInventory().removePileItem(shop.costItemId(), totalCost)) {
            return new RollShopGachaResult(1, rollShopId, 0, progress.getRollShopCounts().getOrDefault(rollShopId, 0), List.of());
        }

        List<GameItem> granted = new ArrayList<>();
        int lastGroup = shop.rewardGroupIds().isEmpty() ? 0 : shop.rewardGroupIds().get(0);
        for (int i = 0; i < gachaCount; i++) {
            if (!shop.rewardGroupIds().isEmpty()) {
                int gid = shop.rewardGroupIds().get(rng.nextInt(shop.rewardGroupIds().size()));
                lastGroup = gid;
                var rewardIds = data.rollShopRewardsByGroup().getOrDefault(gid, List.of());
                if (!rewardIds.isEmpty()) {
                    int rid = rewardIds.get(rng.nextInt(rewardIds.size()));
                    granted.addAll(grantRewardId(rid));
                }
            }
        }
        int newCount = Math.addExact(progress.getRollShopCounts().getOrDefault(rollShopId, 0), gachaCount);
        progress.getRollShopCounts().put(rollShopId, newCount);
        getPlayer().save();
        return new RollShopGachaResult(0, rollShopId, lastGroup, newCount, granted);
    }

    public synchronized RollShopRewardResult takeRollShopReward(int rollShopId) {
        progress.normalize();
        var data = PriorityAGameData.get();
        var shop = data.rollShops().get(rollShopId);
        if (shop == null) return new RollShopRewardResult(1, rollShopId, 0, List.of());
        int count = progress.getRollShopCounts().getOrDefault(rollShopId, 0);
        if (count < 1) return new RollShopRewardResult(1, rollShopId, 0, List.of());
        var claimed = progress.getRollShopClaimedRewardGroups().computeIfAbsent(rollShopId, k -> new LinkedHashSet<>());
        int targetGroup = shop.rewardGroupIds().isEmpty() ? rollShopId : shop.rewardGroupIds().get(0);
        if (!claimed.add(targetGroup)) {
            return new RollShopRewardResult(1, rollShopId, targetGroup, List.of());
        }
        List<GameItem> granted = new ArrayList<>();
        var rewardIds = data.rollShopRewardsByGroup().getOrDefault(targetGroup, List.of());
        if (!rewardIds.isEmpty()) {
            granted.addAll(grantRewardId(rewardIds.get(0)));
        }
        getPlayer().save();
        return new RollShopRewardResult(0, rollShopId, targetGroup, granted);
    }

    // ==================== WolfBro Shooting ====================

    public synchronized List<PriorityAProgress.WolfBroEntry> getWolfBroData() {
        progress.normalize();
        return new ArrayList<>(progress.getWolfBroData().values());
    }

    public synchronized PriorityAProgress.WolfBroEntry updateWolfBroData(int groupId, int level, int score, boolean cleared) {
        progress.normalize();
        if (groupId <= 0) return null;
        var entry = progress.getWolfBroData().computeIfAbsent(groupId, gid -> {
            var e = new PriorityAProgress.WolfBroEntry();
            e.setGroupId(gid);
            return e;
        });
        entry.setLevel(Math.max(entry.getLevel(), level));
        entry.setScore(score);
        entry.setMaxScore(Math.max(entry.getMaxScore(), score));
        if (cleared) entry.setCleared(true);
        getPlayer().save();
        return entry;
    }

    // ==================== BattlePass (Nameless Honor) ====================

    public record BpRewardResult(int retcode, List<GameItem> rewards) {}

    public synchronized int buyBpLevel(int buyCount) {
        progress.normalize();
        if (buyCount < 1 || buyCount > BP_MAX_LEVEL) return 1;
        if (progress.getBpLevel() + buyCount > BP_MAX_LEVEL) return 1;
        int cost = Math.multiplyExact(BP_LEVEL_JADE_COST, buyCount);
        if (getPlayer().getHcoin() < cost) return 1;
        getPlayer().addHCoin(-cost);
        progress.setBpLevel(progress.getBpLevel() + buyCount);
        getPlayer().save();
        return 0;
    }

    public synchronized BpRewardResult takeBpReward(int rewardType, int level, int optionalRewardIdOrIndex) {
        progress.normalize();
        if (level < 1 || level > progress.getBpLevel() || level > BP_MAX_LEVEL) {
            return new BpRewardResult(1, List.of());
        }
        var entry = PriorityAGameData.get().bpLevelsGroup1().get(level);
        if (entry == null) return new BpRewardResult(1, List.of());

        boolean isPremium = (rewardType == 2 || rewardType == 3 || rewardType == 4);
        if (isPremium && !progress.isBpPremiumUnlocked()) {
            return new BpRewardResult(1, List.of());
        }
        Set<Integer> claimedSet = isPremium ? progress.getBpClaimedPremiumLevels() : progress.getBpClaimedFreeLevels();
        if (claimedSet.contains(level)) {
            return new BpRewardResult(1, List.of());
        }

        List<GameItem> granted = new ArrayList<>();
        if (!isPremium) {
            if (entry.freeReward() > 0) granted.addAll(grantRewardId(entry.freeReward()));
        } else {
            if (entry.premiumReward1() > 0) granted.addAll(grantRewardId(entry.premiumReward1()));
            if (entry.premiumReward2() > 0) granted.addAll(grantRewardId(entry.premiumReward2()));
            if (entry.premiumOptional() > 0 && optionalRewardIdOrIndex > 0) {
                granted.addAll(grantRewardId(optionalRewardIdOrIndex));
            }
        }
        claimedSet.add(level);
        getPlayer().save();
        return new BpRewardResult(0, granted);
    }

    public synchronized BpRewardResult takeAllBpRewards(Map<Integer, Integer> optionalByLevel) {
        progress.normalize();
        List<GameItem> all = new ArrayList<>();
        boolean claimedAny = false;
        int maxLv = Math.min(progress.getBpLevel(), BP_MAX_LEVEL);
        for (int lv = 1; lv <= maxLv; lv++) {
            var entry = PriorityAGameData.get().bpLevelsGroup1().get(lv);
            if (entry == null) continue;
            if (!progress.getBpClaimedFreeLevels().contains(lv)) {
                if (entry.freeReward() > 0) all.addAll(grantRewardId(entry.freeReward()));
                progress.getBpClaimedFreeLevels().add(lv);
                claimedAny = true;
            }
            if (progress.isBpPremiumUnlocked() && !progress.getBpClaimedPremiumLevels().contains(lv)) {
                if (entry.premiumReward1() > 0) all.addAll(grantRewardId(entry.premiumReward1()));
                if (entry.premiumReward2() > 0) all.addAll(grantRewardId(entry.premiumReward2()));
                int opt = optionalByLevel != null ? optionalByLevel.getOrDefault(lv, 0) : 0;
                if (entry.premiumOptional() > 0 && opt > 0) all.addAll(grantRewardId(opt));
                progress.getBpClaimedPremiumLevels().add(lv);
                claimedAny = true;
            }
        }
        if (!claimedAny) return new BpRewardResult(1, List.of());
        getPlayer().save();
        return new BpRewardResult(0, all);
    }

    // ==================== Profile / Gender / Preset Lineup ====================

    public record GenderResult(int retcode, int newPathId) {}

    public synchronized GenderResult setPlayerGender(int genderVal) {
        PlayerGender target = switch (genderVal) {
            case 1 -> PlayerGender.GENDER_MAN;
            case 2 -> PlayerGender.GENDER_WOMAN;
            default -> null;
        };
        if (target == null) {
            return new GenderResult(1, 0);
        }
        // Find matching Trailblazer multi-path for requested gender
        int curPath = getPlayer().getCurAvatarPathId(GameConstants.TRAILBLAZER_AVATAR_ID);
        int targetPath = curPath;
        var curExcel = GameData.getMultiplePathAvatarExcelMap().get(curPath);
        if (curExcel != null && curExcel.getGender() != target) {
            // Switch to opposite-gender counterpart (odd/even ID pair: 8001<->8002, 8003<->8004, 8005<->8006, 8007<->8008)
            int alt = (curPath % 2 == 1) ? (curPath + 1) : (curPath - 1);
            if (GameData.getMultiplePathAvatarExcelMap().get(alt) != null) {
                targetPath = alt;
            }
        }
        getPlayer().setGender(target);
        if (targetPath > 0 && targetPath != curPath) {
            int applied = getPlayer().setAvatarPath(targetPath);
            if (applied > 0) targetPath = applied;
        } else {
            getPlayer().save();
        }
        return new GenderResult(0, targetPath);
    }

    public synchronized int markPresetLineup(int index, boolean favourite) {
        progress.normalize();
        if (index < 0 || index >= GameConstants.DEFAULT_TEAMS) return 1;
        if (favourite) progress.getFavouriteLineupIndices().add(index);
        else progress.getFavouriteLineupIndices().remove(index);
        getPlayer().save();
        return 0;
    }

    public synchronized boolean setDisplayAvatarInfo(boolean display) {
        progress.normalize();
        progress.setDisplayAvatarInfo(display);
        getPlayer().save();
        return display;
    }

    public synchronized boolean unlockPersonalCard(int cardId) {
        progress.normalize();
        if (cardId <= 0 || !PriorityAGameData.get().validPersonalCardIds().contains(cardId)) return false;
        boolean added = progress.getUnlockedPersonalCards().add(cardId);
        if (added) {
            getPlayer().save();
        }
        return true;
    }

    public synchronized int unlockAllPersonalCards() {
        progress.normalize();
        int count = 0;
        for (int cardId : PriorityAGameData.get().validPersonalCardIds()) {
            progress.getUnlockedPersonalCards().add(cardId);
            count++;
        }
        getPlayer().save();
        return count;
    }

    public synchronized Set<Integer> getUnlockedPersonalCards() {
        progress.normalize();
        return Collections.unmodifiableSet(progress.getUnlockedPersonalCards());
    }

    public synchronized int setPersonalCard(int cardId) {
        progress.normalize();
        if (cardId <= 0 || !PriorityAGameData.get().validPersonalCardIds().contains(cardId)) return 1;
        progress.getUnlockedPersonalCards().add(cardId);
        progress.setPersonalCardId(cardId);
        getPlayer().save();
        return 0;
    }

    // ==================== Friend / Assist / Chat / Emoji ====================

    public synchronized int setAssist(int uid, int avatarId) {
        progress.normalize();
        if (uid < 0 || avatarId < 0) return 1;
        progress.setSelectedAssistUid(uid);
        progress.setSelectedAssistAvatarId(avatarId);
        getPlayer().save();
        return 0;
    }

    public record AssistRewardResult(int retcode, List<GameItem> rewards) {}

    public synchronized AssistRewardResult takeAssistReward() {
        progress.normalize();
        String today = LocalDate.now(ZoneOffset.UTC).toString();
        if (!today.equals(progress.getAssistRewardDay())) {
            progress.setAssistRewardDay(today);
            progress.setAssistRewardClaimedToday(0);
            if (progress.getAssistRewardPendingCredits() <= 0) {
                progress.setAssistRewardPendingCredits(2000);
            }
        }
        int remainingCap = Math.max(0, ASSIST_DAILY_CREDIT_CAP - progress.getAssistRewardClaimedToday());
        int claimable = Math.min(progress.getAssistRewardPendingCredits(), remainingCap);
        if (claimable <= 0) {
            return new AssistRewardResult(1, List.of());
        }
        List<GameItem> granted = List.of();
        var coinExcel = GameData.getItemExcelMap().get(GameConstants.MATERIAL_COIN_ID);
        if (coinExcel != null) {
            var gi = new GameItem(coinExcel, claimable);
            getPlayer().getInventory().addItems(List.of(gi));
            granted = List.of(gi);
        }
        progress.setAssistRewardPendingCredits(progress.getAssistRewardPendingCredits() - claimable);
        progress.setAssistRewardClaimedToday(progress.getAssistRewardClaimedToday() + claimable);
        getPlayer().save();
        return new AssistRewardResult(0, granted);
    }

    public synchronized int addBlacklist(int uid) {
        progress.normalize();
        if (uid <= 0 || uid == getPlayer().getUid()) return 1;
        if (progress.getBlacklistUids().contains(uid)) return 1;
        if (progress.getBlacklistUids().size() >= MAX_BLACKLIST) return 1;
        progress.getBlacklistUids().add(uid);
        progress.getMarkedFriendUids().remove(uid);
        getPlayer().save();
        return 0;
    }

    public synchronized int deleteBlacklist(int uid) {
        progress.normalize();
        if (uid <= 0 || !progress.getBlacklistUids().remove(uid)) return 1;
        getPlayer().save();
        return 0;
    }

    public synchronized int setFriendRemarkName(int uid, String remark) {
        progress.normalize();
        if (uid <= 0 || remark == null || remark.length() > 32) return 1;
        String trimmed = remark.trim();
        if (trimmed.isEmpty()) progress.getFriendRemarks().remove(uid);
        else progress.getFriendRemarks().put(uid, trimmed);
        getPlayer().save();
        return 0;
    }

    public synchronized int setFriendMark(int uid, boolean marked) {
        progress.normalize();
        if (uid <= 0) return 1;
        if (marked) progress.getMarkedFriendUids().add(uid);
        else progress.getMarkedFriendUids().remove(uid);
        getPlayer().save();
        return 0;
    }

    public synchronized boolean setForbidOtherApplyFriend(boolean forbid) {
        progress.normalize();
        progress.setForbidOtherApplyFriend(forbid);
        getPlayer().save();
        return forbid;
    }

    public synchronized List<Integer> getMarkedEmojis() {
        progress.normalize();
        return new ArrayList<>(progress.getMarkedEmojiIds());
    }

    public synchronized int markChatEmoji(int emojiId, boolean marked) {
        progress.normalize();
        if (emojiId <= 0 || !PriorityAGameData.get().validEmojiIds().contains(emojiId)) return 1;
        if (marked) {
            if (progress.getMarkedEmojiIds().size() >= MAX_MARKED_EMOJIS && !progress.getMarkedEmojiIds().contains(emojiId)) {
                return 1;
            }
            progress.getMarkedEmojiIds().add(emojiId);
        } else {
            progress.getMarkedEmojiIds().remove(emojiId);
        }
        getPlayer().save();
        return 0;
    }

    public synchronized List<Integer> batchMarkChatEmoji(List<Integer> requestedIds) {
        progress.normalize();
        var valid = PriorityAGameData.get().validEmojiIds();
        Set<Integer> next = new LinkedHashSet<>();
        if (requestedIds != null) {
            for (int id : requestedIds) {
                if (next.size() >= MAX_MARKED_EMOJIS) break;
                if (id > 0 && valid.contains(id)) next.add(id);
            }
        }
        progress.setMarkedEmojiIds(next);
        getPlayer().save();
        return new ArrayList<>(next);
    }

    public synchronized void recordChatFriend(int friendUid) {
        if (friendUid <= 0) return;
        progress.normalize();
        progress.getChatFriendLastTime().put(friendUid, Instant.now().getEpochSecond());
        getPlayer().save();
    }

    public synchronized Map<Integer, Long> getChatFriendHistory() {
        progress.normalize();
        return new LinkedHashMap<>(progress.getChatFriendLastTime());
    }

    // ---- Shared helper ----

    private List<GameItem> grantRewardId(int rewardId) {
        if (rewardId <= 0) return List.of();
        var reward = GameData.getRewardExcelMap().get(rewardId);
        if (reward == null || reward.getRewards() == null) return List.of();
        return getPlayer().getInventory().addItems(reward.getRewards(), true);
    }
}
