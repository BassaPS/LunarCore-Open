package emu.lunarcore.game.misc;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.morphia.annotations.Entity;
import lombok.Getter;
import lombok.Setter;

/**
 * Persisted player progression for Archive favourites, Assignments (Expeditions),
 * SMS Messages, Phone Case, Daily Pom-Pom meet, Relic Filter Plans,
 * Trailblaze Level Rewards, Stamina Exchange, Growth Target,
 * Relic Presets, Relic SmartWear Plans & Pins, Offerings, CityShop Rewards, and HeartDial.
 */
@Getter
@Setter
@Entity(useDiscriminator = false)
public class MiscSystemsProgress {
    private Set<Integer> favouriteArchiveIds = new LinkedHashSet<>();

    // Assignments / Expeditions (time-accumulation up to 30h, max 4 active)
    private List<Integer> activeExpeditionIds = new ArrayList<>();
    private long expeditionStartEpochSec;

    // SMS Messages
    private Set<Integer> finishedMessageSectionIds = new LinkedHashSet<>();
    private Set<Integer> finishedMessageItemIds = new LinkedHashSet<>();
    private Set<Integer> finishedPerformSectionIds = new LinkedHashSet<>();

    // Phone & Pom-Pom
    private int selectedPhoneCase;
    private String lastPamMeetDay = "";

    // Relic Filter Plans
    private Map<Integer, RelicFilterPlan> relicFilterPlans = new LinkedHashMap<>();

    // ---- Priority S (v69) ----

    // Trailblaze Level Rewards (PlayerLevelConfig)
    private Set<Integer> takenPlayerLevelRewards = new LinkedHashSet<>();

    // Daily Stamina Exchange (max 8/day)
    private String staminaExchangeDay = "";
    private int staminaExchangeTimes;

    // Growth Target Avatar
    private int growthTargetAvatarId;
    private int growthTargetType;
    private List<Integer> growthTargetList = new ArrayList<>();

    // Relic Preset Plans (per planId)
    private Map<Integer, RelicPresetPlan> relicPresetPlans = new LinkedHashMap<>();

    // Relic SmartWear Plans (per planId) & Pin Relics (per avatarId)
    private Map<Integer, SmartWearPlan> smartWearPlans = new LinkedHashMap<>();
    private Map<Integer, List<SmartWearPin>> smartWearPinsByAvatar = new LinkedHashMap<>();

    // Offering (奉納: non-GridFight offerings)
    private Map<Integer, OfferingProgress> offeringProgressMap = new LinkedHashMap<>();

    // World Shop / CityShop cumulative spend & claimed reward levels
    private Map<Integer, Integer> cityShopTotalSpent = new LinkedHashMap<>();
    private Map<Integer, Set<Integer>> cityShopClaimedLevels = new LinkedHashMap<>();

    // HeartDial / Clockwork (クロックトリック)
    private Map<Integer, HeartDialScriptState> heartDialScripts = new LinkedHashMap<>();
    private Set<Integer> heartDialFinishedDialogues = new LinkedHashSet<>();
    private int heartDialTracedScriptId;
    private int heartDialTracedStep;

    // MapRotation energy per region
    private int mapRotationEnergy = 2;

    @Getter
    @Setter
    @Entity(useDiscriminator = false)
    public static class RelicFilterPlan {
        private int slotIndex;
        private String name = "";
        private boolean marked;
        private int avatarId;
        private long updateTime;
        private byte[] iconBytes;
        private byte[] settingsBytes;
    }

    @Getter
    @Setter
    @Entity(useDiscriminator = false)
    public static class RelicPresetPlan {
        private int planId;
        private int avatarId;
        private String name = "";
        private int sourceType;
        private int iconType;
        private List<Integer> relicUids = new ArrayList<>();
    }

    @Getter
    @Setter
    @Entity(useDiscriminator = false)
    public static class SmartWearPlan {
        private int planId;
        private int avatarId;
        private List<Integer> insideRelicList = new ArrayList<>();
        private List<Integer> outsideRelicList = new ArrayList<>();
    }

    @Getter
    @Setter
    @Entity(useDiscriminator = false)
    public static class SmartWearPin {
        private int avatarId;
        private int slotEnum;
        private List<Integer> setIds = new ArrayList<>();
        private List<Integer> mainAffixIds = new ArrayList<>();
        private List<Integer> relicUids = new ArrayList<>();
    }

    @Getter
    @Setter
    @Entity(useDiscriminator = false)
    public static class OfferingProgress {
        private int offeringId;
        private int totalExp;
        private Set<Integer> takenRewardLevels = new LinkedHashSet<>();
    }

    @Getter
    @Setter
    @Entity(useDiscriminator = false)
    public static class HeartDialScriptState {
        private int scriptId;
        private int curEmotionType;
        private int step;
        private boolean unlocked;
        private boolean itemSubmitted;
    }

    public void normalize() {
        if (favouriteArchiveIds == null) favouriteArchiveIds = new LinkedHashSet<>();
        if (activeExpeditionIds == null) activeExpeditionIds = new ArrayList<>();
        if (finishedMessageSectionIds == null) finishedMessageSectionIds = new LinkedHashSet<>();
        if (finishedMessageItemIds == null) finishedMessageItemIds = new LinkedHashSet<>();
        if (finishedPerformSectionIds == null) finishedPerformSectionIds = new LinkedHashSet<>();
        if (lastPamMeetDay == null) lastPamMeetDay = "";
        if (relicFilterPlans == null) relicFilterPlans = new LinkedHashMap<>();
        if (takenPlayerLevelRewards == null) takenPlayerLevelRewards = new LinkedHashSet<>();
        if (staminaExchangeDay == null) staminaExchangeDay = "";
        if (growthTargetList == null) growthTargetList = new ArrayList<>();
        if (relicPresetPlans == null) relicPresetPlans = new LinkedHashMap<>();
        if (smartWearPlans == null) smartWearPlans = new LinkedHashMap<>();
        if (smartWearPinsByAvatar == null) smartWearPinsByAvatar = new LinkedHashMap<>();
        if (offeringProgressMap == null) offeringProgressMap = new LinkedHashMap<>();
        if (cityShopTotalSpent == null) cityShopTotalSpent = new LinkedHashMap<>();
        if (cityShopClaimedLevels == null) cityShopClaimedLevels = new LinkedHashMap<>();
        if (heartDialScripts == null) heartDialScripts = new LinkedHashMap<>();
        if (heartDialFinishedDialogues == null) heartDialFinishedDialogues = new LinkedHashSet<>();
    }
}
