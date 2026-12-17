package emu.lunarcore.game.prioritya;

import java.util.*;

import dev.morphia.annotations.Entity;
import lombok.Getter;
import lombok.Setter;

/**
 * Persisted player progression for Priority A systems (v70):
 * SyncTask, TalkEvent rewards, SaveRaid / ChallengeRaid / RaidCollection, Pam mission expiry,
 * TrainVisitor, RollShop, WolfBro shooting, BattlePass (level/exp/claimed),
 * Profile (personal card, display avatar info, favourite lineups),
 * Friend/Assist management (blacklist, remarks, marks, forbid apply, assist reward daily cap),
 * and Chat/Emoji persistence.
 */
@Getter
@Setter
@Entity(useDiscriminator = false)
public class PriorityAProgress {
    // Story / Talk / Raid / Pam
    private Set<String> syncedTaskKeys = new LinkedHashSet<>();
    private Set<Integer> takenTalkEventRewardIds = new LinkedHashSet<>();
    private Set<Integer> clearedChallengeRaidIds = new LinkedHashSet<>();
    private Set<Integer> claimedChallengeRaidIds = new LinkedHashSet<>();
    private Set<Integer> clearedRaidCollectionIds = new LinkedHashSet<>();
    private Set<Integer> expiredPamMissionIds = new LinkedHashSet<>();
    private Map<String, SaveRaidState> savedRaids = new LinkedHashMap<>();

    // TrainVisitor
    private Set<Integer> finishedVisitorIds = new LinkedHashSet<>();
    private Set<Integer> claimedVisitorBehaviorIds = new LinkedHashSet<>();

    // RollShop (Golden Capsule Machine)
    private Map<Integer, Integer> rollShopCounts = new LinkedHashMap<>();
    private Map<Integer, Set<Integer>> rollShopClaimedRewardGroups = new LinkedHashMap<>();

    // WolfBro Shooting
    private Map<Integer, WolfBroEntry> wolfBroData = new LinkedHashMap<>();

    // BattlePass (Nameless Honor)
    private int bpLevel = 1;
    private int bpExp;
    private boolean bpPremiumUnlocked;
    private Set<Integer> bpClaimedFreeLevels = new LinkedHashSet<>();
    private Set<Integer> bpClaimedPremiumLevels = new LinkedHashSet<>();

    // Profile & Lineup
    private boolean displayAvatarInfo = true;
    private int personalCardId = 253000;
    private Set<Integer> unlockedPersonalCards = new LinkedHashSet<>();
    private Set<Integer> favouriteLineupIndices = new LinkedHashSet<>();
    private List<Integer> equippedPlayerOutfits = new ArrayList<>();
    private Boolean displayHeadFrame = Boolean.TRUE;
    private Boolean displayCollection = Boolean.TRUE;
    private Boolean displayDiary = Boolean.TRUE;
    private Boolean displayRecord = Boolean.TRUE;
    private Boolean displayOnlineStatus = Boolean.TRUE;

    public boolean isDisplayHeadFrameEnabled() { return displayHeadFrame == null || displayHeadFrame; }
    public boolean isDisplayCollectionEnabled() { return displayCollection == null || displayCollection; }
    public boolean isDisplayDiaryEnabled() { return displayDiary == null || displayDiary; }
    public boolean isDisplayRecordEnabled() { return displayRecord == null || displayRecord; }
    public boolean isDisplayOnlineStatusEnabled() { return displayOnlineStatus == null || displayOnlineStatus; }

    // Friend & Assist
    private int selectedAssistUid;
    private int selectedAssistAvatarId;
    private String assistRewardDay = "";
    private int assistRewardPendingCredits = 2000;
    private int assistRewardClaimedToday;
    private Set<Integer> blacklistUids = new LinkedHashSet<>();
    private Map<Integer, String> friendRemarks = new LinkedHashMap<>();
    private Set<Integer> markedFriendUids = new LinkedHashSet<>();
    private boolean forbidOtherApplyFriend;

    // Chat & Emoji
    private Set<Integer> markedEmojiIds = new LinkedHashSet<>();
    private Map<Integer, Long> chatFriendLastTime = new LinkedHashMap<>();

    @Getter
    @Setter
    @Entity(useDiscriminator = false)
    public static class SaveRaidState {
        private int raidId;
        private int worldLevel;
        private boolean isSaveData;
    }

    @Getter
    @Setter
    @Entity(useDiscriminator = false)
    public static class WolfBroEntry {
        private int groupId;
        private int level;
        private int score;
        private boolean cleared;
        private int maxScore;
    }

    public void normalize() {
        if (syncedTaskKeys == null) syncedTaskKeys = new LinkedHashSet<>();
        if (takenTalkEventRewardIds == null) takenTalkEventRewardIds = new LinkedHashSet<>();
        if (clearedChallengeRaidIds == null) clearedChallengeRaidIds = new LinkedHashSet<>();
        if (claimedChallengeRaidIds == null) claimedChallengeRaidIds = new LinkedHashSet<>();
        if (clearedRaidCollectionIds == null) clearedRaidCollectionIds = new LinkedHashSet<>();
        if (expiredPamMissionIds == null) expiredPamMissionIds = new LinkedHashSet<>();
        if (savedRaids == null) savedRaids = new LinkedHashMap<>();
        if (finishedVisitorIds == null) finishedVisitorIds = new LinkedHashSet<>();
        if (claimedVisitorBehaviorIds == null) claimedVisitorBehaviorIds = new LinkedHashSet<>();
        if (rollShopCounts == null) rollShopCounts = new LinkedHashMap<>();
        if (rollShopClaimedRewardGroups == null) rollShopClaimedRewardGroups = new LinkedHashMap<>();
        if (wolfBroData == null) wolfBroData = new LinkedHashMap<>();
        if (unlockedPersonalCards == null) unlockedPersonalCards = new LinkedHashSet<>();
        if (bpLevel < 1) bpLevel = 1;
        if (bpClaimedFreeLevels == null) bpClaimedFreeLevels = new LinkedHashSet<>();
        if (bpClaimedPremiumLevels == null) bpClaimedPremiumLevels = new LinkedHashSet<>();
        if (favouriteLineupIndices == null) favouriteLineupIndices = new LinkedHashSet<>();
        if (equippedPlayerOutfits == null) equippedPlayerOutfits = new ArrayList<>();
        if (displayHeadFrame == null) displayHeadFrame = Boolean.TRUE;
        if (displayCollection == null) displayCollection = Boolean.TRUE;
        if (displayDiary == null) displayDiary = Boolean.TRUE;
        if (displayRecord == null) displayRecord = Boolean.TRUE;
        if (displayOnlineStatus == null) displayOnlineStatus = Boolean.TRUE;
        if (assistRewardDay == null) assistRewardDay = "";
        if (blacklistUids == null) blacklistUids = new LinkedHashSet<>();
        if (friendRemarks == null) friendRemarks = new LinkedHashMap<>();
        if (markedFriendUids == null) markedFriendUids = new LinkedHashSet<>();
        if (markedEmojiIds == null) markedEmojiIds = new LinkedHashSet<>();
        if (chatFriendLastTime == null) chatFriendLastTime = new LinkedHashMap<>();
    }
}
