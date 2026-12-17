package emu.lunarcore.game.memoir;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.morphia.annotations.Entity;

/**
 * Persistent player progress for the 4 permanent Conventional Memoir (常時略伝) events:
 * DrinkMaker (50009), Heliobus (50006), Museum (50002), and AetherDivide (50005).
 * Lazy-initialized on Player so existing MongoDB documents require zero migration.
 */
@Entity(useDiscriminator = false)
public class MemoirProgress {
    public DrinkMakerState drinkMaker = new DrinkMakerState();
    public HeliobusState heliobus = new HeliobusState();
    public MuseumState museum = new MuseumState();
    public AetherDivideState aetherDivide = new AetherDivideState();

    public void normalize() {
        if (drinkMaker == null) drinkMaker = new DrinkMakerState();
        drinkMaker.normalize();
        if (heliobus == null) heliobus = new HeliobusState();
        heliobus.normalize();
        if (museum == null) museum = new MuseumState();
        museum.normalize();
        if (aetherDivide == null) aetherDivide = new AetherDivideState();
        aetherDivide.normalize();
    }

    // ==================== 1. DrinkMaker (杯の中の逸話) ====================

    @Entity(useDiscriminator = false)
    public static class DrinkData {
        public List<Integer> ingredients = new ArrayList<>();
        public int ice;
        public int cup;
        public int decoration;
        public int formulaId;

        public void normalize() {
            if (ingredients == null) ingredients = new ArrayList<>();
        }
    }

    @Entity(useDiscriminator = false)
    public static class DrinkGuestState {
        public int guestId;
        public int faith;
        public List<Integer> unlockedDrinks = new ArrayList<>();

        public DrinkGuestState() {}
        public DrinkGuestState(int guestId) { this.guestId = guestId; }

        public void normalize() {
            if (unlockedDrinks == null) unlockedDrinks = new ArrayList<>();
        }
    }

    @Entity(useDiscriminator = false)
    public static class DrinkCheersRecord {
        public int guestId;
        public DrinkData drink = new DrinkData();
        public List<Integer> commentIds = new ArrayList<>();
        public boolean finished;

        public DrinkCheersRecord() {}
        public DrinkCheersRecord(int guestId) { this.guestId = guestId; }

        public void normalize() {
            if (drink == null) drink = new DrinkData();
            drink.normalize();
            if (commentIds == null) commentIds = new ArrayList<>();
        }
    }

    @Entity(useDiscriminator = false)
    public static class DrinkMakerState {
        public int level = 1;
        public int exp;
        public int tips;
        public int day = 1;
        public int curPhase = 1;
        public int nextSequenceId = 11;
        public DrinkData lastDrink = new DrinkData();
        public List<Integer> unlockedFormulas = new ArrayList<>();
        public Map<Integer, DrinkGuestState> guests = new LinkedHashMap<>();
        public Set<Integer> clearedChallenges = new LinkedHashSet<>();
        public int cheersGroupId = 1;
        public int cheersFinishNum;
        public Map<Integer, DrinkCheersRecord> cheersRecords = new LinkedHashMap<>();

        public void normalize() {
            if (level <= 0) level = 1;
            if (day <= 0) day = 1;
            if (curPhase <= 0) curPhase = 1;
            if (nextSequenceId <= 0) nextSequenceId = 11;
            if (lastDrink == null) lastDrink = new DrinkData();
            lastDrink.normalize();
            if (unlockedFormulas == null) unlockedFormulas = new ArrayList<>();
            if (guests == null) guests = new LinkedHashMap<>();
            guests.values().forEach(DrinkGuestState::normalize);
            if (clearedChallenges == null) clearedChallenges = new LinkedHashSet<>();
            if (cheersGroupId <= 0) cheersGroupId = 1;
            if (cheersRecords == null) cheersRecords = new LinkedHashMap<>();
            cheersRecords.values().forEach(DrinkCheersRecord::normalize);
        }
    }

    // ==================== 2. Heliobus (狐斎志異) ====================

    @Entity(useDiscriminator = false)
    public static class HeliobusPostState {
        public int postId;
        public int titleId;
        public int contentId;
        public int likes;
        public int extra;
        public boolean isRead;
        public boolean isLiked;
        public List<Integer> commentIds = new ArrayList<>();

        public HeliobusPostState() {}
        public HeliobusPostState(int postId) { this.postId = postId; }

        public void normalize() {
            if (commentIds == null) commentIds = new ArrayList<>();
        }
    }

    @Entity(useDiscriminator = false)
    public static class HeliobusChallengeState {
        public int challengeId;
        public boolean finished;
        public int stars;

        public HeliobusChallengeState() {}
        public HeliobusChallengeState(int challengeId) { this.challengeId = challengeId; }
    }

    @Entity(useDiscriminator = false)
    public static class HeliobusLineupState {
        public int groupId;
        public int skillId;
        public List<Integer> avatarIds = new ArrayList<>();

        public HeliobusLineupState() {}
        public HeliobusLineupState(int groupId) { this.groupId = groupId; }

        public void normalize() {
            if (avatarIds == null) avatarIds = new ArrayList<>();
        }
    }

    @Entity(useDiscriminator = false)
    public static class HeliobusState {
        public int phase = 1;
        public int level = 1;
        public int fans = 10000;
        public int income = 20;
        public int curChallengeId;
        public int selectedSkillId = 10001;
        public Set<Integer> unlockedSkills = new LinkedHashSet<>();
        public Map<Integer, HeliobusPostState> posts = new LinkedHashMap<>();
        public Map<Integer, HeliobusChallengeState> challenges = new LinkedHashMap<>();
        public Map<Integer, HeliobusLineupState> lineups = new LinkedHashMap<>();

        public void normalize() {
            if (phase <= 0) phase = 1;
            if (level <= 0) level = 1;
            if (selectedSkillId <= 0) selectedSkillId = 10001;
            if (unlockedSkills == null) unlockedSkills = new LinkedHashSet<>();
            if (posts == null) posts = new LinkedHashMap<>();
            posts.values().forEach(HeliobusPostState::normalize);
            if (challenges == null) challenges = new LinkedHashMap<>();
            if (lineups == null) lineups = new LinkedHashMap<>();
            lineups.values().forEach(HeliobusLineupState::normalize);
        }
    }

    // ==================== 3. Museum (ベロブルグ歴史文化博物館) ====================

    @Entity(useDiscriminator = false)
    public static class MuseumAreaState {
        public int areaId;
        public int level = 1;
        public int statA = 1;
        public int statB = 1;
        public int statC = 1;
        public Map<Integer, Integer> staffSlots = new LinkedHashMap<>();

        public MuseumAreaState() {}
        public MuseumAreaState(int areaId) { this.areaId = areaId; }

        public void normalize() {
            if (level <= 0) level = 1;
            if (statA <= 0) statA = 1;
            if (statB <= 0) statB = 1;
            if (statC <= 0) statC = 1;
            if (staffSlots == null) staffSlots = new LinkedHashMap<>();
        }
    }

    @Entity(useDiscriminator = false)
    public static class MuseumState {
        public int level = 1;
        public int exp;
        public int funds = 50000;
        public int curTurn = 1;
        public int totalTurns;
        public int lastTurnFundGain;
        public int targetId = 1;
        public Map<Integer, MuseumAreaState> areas = new LinkedHashMap<>();
        public Set<Integer> ownedStaffIds = new LinkedHashSet<>();
        public Set<Integer> ownedExhibitIds = new LinkedHashSet<>();
        public Set<Integer> claimedCollectRewards = new LinkedHashSet<>();
        public Set<Integer> completedRandomEvents = new LinkedHashSet<>();
        public Map<Integer, Integer> randomEventChoices = new LinkedHashMap<>();

        public void normalize() {
            if (level <= 0) level = 1;
            if (curTurn <= 0) curTurn = 1;
            if (targetId <= 0) targetId = 1;
            if (areas == null) areas = new LinkedHashMap<>();
            areas.values().forEach(MuseumAreaState::normalize);
            if (ownedStaffIds == null) ownedStaffIds = new LinkedHashSet<>();
            if (ownedExhibitIds == null) ownedExhibitIds = new LinkedHashSet<>();
            if (claimedCollectRewards == null) claimedCollectRewards = new LinkedHashSet<>();
            if (completedRandomEvents == null) completedRandomEvents = new LinkedHashSet<>();
            if (randomEventChoices == null) randomEventChoices = new LinkedHashMap<>();
        }
    }

    // ==================== 4. AetherDivide (エーテル戦線) ====================

    @Entity(useDiscriminator = false)
    public static class AetherSpiritState {
        public int spiritId;
        public int promotion = 1;
        public int exp;
        public int spCur = 2;
        public int spMax = 3;
        public Map<Integer, Integer> passiveSlots = new LinkedHashMap<>();

        public AetherSpiritState() {}
        public AetherSpiritState(int spiritId) { this.spiritId = spiritId; }

        public void normalize() {
            if (promotion <= 0) promotion = 1;
            if (spMax <= 0) spMax = 3;
            if (passiveSlots == null) passiveSlots = new LinkedHashMap<>();
        }
    }

    @Entity(useDiscriminator = false)
    public static class AetherDivideState {
        public int trainerLevel = 1;
        public int curLineupSlot;
        public int endlessIndex;
        public int spCount = 5;
        public int curChallengeId;
        public Map<Integer, AetherSpiritState> spirits = new LinkedHashMap<>();
        public Map<Integer, Integer> passiveSkillBag = new LinkedHashMap<>();
        public Map<Integer, List<Integer>> lineups = new LinkedHashMap<>();
        public Set<Integer> finishedChallengeIds = new LinkedHashSet<>();
        public Set<Integer> claimedChallengeRewards = new LinkedHashSet<>();

        public void normalize() {
            if (trainerLevel <= 0) trainerLevel = 1;
            if (spirits == null) spirits = new LinkedHashMap<>();
            spirits.values().forEach(AetherSpiritState::normalize);
            if (passiveSkillBag == null) passiveSkillBag = new LinkedHashMap<>();
            if (lineups == null) lineups = new LinkedHashMap<>();
            if (finishedChallengeIds == null) finishedChallengeIds = new LinkedHashSet<>();
            if (claimedChallengeRewards == null) claimedChallengeRewards = new LinkedHashSet<>();
        }
    }
}
