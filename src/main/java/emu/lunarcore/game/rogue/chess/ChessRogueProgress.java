package emu.lunarcore.game.rogue.chess;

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
 * Persisted progression and active honeycomb run state for both:
 * - Simulated Universe: Swarm Disaster (宇宙の蝗害 / 繁殖)
 * - Simulated Universe: Gold and Gears (黄金と機械)
 */
@Getter
@Setter
@Entity(useDiscriminator = false)
public class ChessRogueProgress {
    // Swarm Disaster (宇宙の蝗害 / 繁殖) persistent state
    private Set<Integer> unlockedSwarmAreaIds = new LinkedHashSet<>(List.of(101, 102, 103, 201, 202, 203));
    private Set<Integer> clearedSwarmAreaIds = new LinkedHashSet<>();
    private Map<Integer, Integer> swarmAeonPoints = new LinkedHashMap<>();
    private Set<Integer> enabledSwarmTalentIds = new LinkedHashSet<>();
    private Set<Integer> unlockedSwarmStoryIds = new LinkedHashSet<>();
    private Set<Integer> finishedSwarmSubStoryIds = new LinkedHashSet<>();
    private Map<Integer, Integer> aeonTalkCounts = new LinkedHashMap<>();
    private boolean propagationPathUnlocked;

    // Gold and Gears (黄金と機械 / Nous) persistent state
    private Set<Integer> unlockedNousAreaIds = new LinkedHashSet<>(List.of(301, 302, 303, 401));
    private Set<Integer> clearedNousAreaIds = new LinkedHashSet<>();
    private Set<Integer> unlockedNousDiceBranches = new LinkedHashSet<>();
    private Map<Integer, List<Integer>> customDiceFaces = new LinkedHashMap<>();
    private int nousTalentPoints;
    private Set<Integer> enabledNousTalentIds = new LinkedHashSet<>();
    private Set<Integer> unlockedNousConundrums = new LinkedHashSet<>();
    private Map<Integer, Integer> nousMainStoryStatus = new LinkedHashMap<>();
    private Set<Integer> finishedNousSubStoryIds = new LinkedHashSet<>();
    private boolean eruditionPathUnlocked;
    private boolean teachingLevelSkipped;

    // Active run (null or active=false when not in a run)
    private ActiveRun activeRun;
    private LastSettlement lastSettlement;

    @Getter
    @Setter
    @Entity(useDiscriminator = false)
    public static class BoardCell {
        private int id;
        private int roomId;
        private int posX;
        private int posY;
        private int cellType;   // 1=Empty, 2=Combat, 3=Elite, 4=Boss, 5=Event, 6=Bonus, 7=Adventure, 8=Rest, 9=Shop, 10=SwarmCombat, 11=SwarmEvent, 12=SwarmBoss, 13=AbnormalEvent, 14=SelfCognition
        private int beaconType; // 0=None, 1=Enhanced, 2=Mutation, 3=BlessingTrotter, 4=CurioTrotter, 5=Double(Nous), 6=Choice(Nous)
        private boolean unlocked;
        private boolean visited;
        private List<Integer> nextCellIds = new ArrayList<>();

        public BoardCell() {}

        public BoardCell(int id, int roomId, int posX, int posY, int cellType, int beaconType, boolean unlocked) {
            this.id = id;
            this.roomId = roomId;
            this.posX = posX;
            this.posY = posY;
            this.cellType = cellType;
            this.beaconType = beaconType;
            this.unlocked = unlocked;
        }
    }

    @Getter
    @Setter
    @Entity(useDiscriminator = false)
    public static class ActiveRun {
        private boolean active;
        private boolean nous; // false = Swarm Disaster, true = Gold and Gears
        private int areaId;
        private int aeonId;
        private int diceBranchId;
        private List<Integer> bannedAeonIds = new ArrayList<>();
        private List<Integer> conundrumIds = new ArrayList<>();
        private List<Integer> lineupAvatarIds = new ArrayList<>();

        private int layerIndex; // 0=Plane I, 1=Plane II, 2=Plane III
        private int layerId;
        private int countdown;
        private int interferenceLevel; // Planar Disarray (干渉レベル, 0..20+)
        private int cognitionValue;    // Gold & Gears self-cognition value (-40..+40)
        private int swarmAlertLevel;   // Swarm Disaster alert level (0..3)

        private int rerollCount;
        private int cheatCount;
        private int diceStatus;        // 0=Idle, 1=Rolled, 2=Confirmed
        private int lastRolledSurfaceId;
        private List<Integer> diceFaces = new ArrayList<>();
        private int passiveAccumulateValue;

        private int fragments;
        private Map<Integer, Integer> buffs = new LinkedHashMap<>();
        private List<Integer> miracles = new ArrayList<>();
        private List<Integer> decayEffects = new ArrayList<>();
        private int extrapolationPathId;
        private int currentSubStoryId;

        private int boardWidth;
        private int boardHeight;
        private int currentCellId;
        private int selectedCellId;
        private boolean layerBossDefeated;
        private int clearedCellsCount;
        private List<BoardCell> cells = new ArrayList<>();
    }

    @Getter
    @Setter
    @Entity(useDiscriminator = false)
    public static class LastSettlement {
        private boolean nous;
        private int areaId;
        private int difficulty;
        private boolean finished;
        private int score;
        private int talentPointsEarned;
        private int clearedCells;
    }

    public Set<Integer> getUnlockedSwarmAreaIds() {
        if (unlockedSwarmAreaIds == null) unlockedSwarmAreaIds = new LinkedHashSet<>(List.of(101, 102, 103, 201, 202, 203));
        return unlockedSwarmAreaIds;
    }

    public Set<Integer> getClearedSwarmAreaIds() {
        if (clearedSwarmAreaIds == null) clearedSwarmAreaIds = new LinkedHashSet<>();
        return clearedSwarmAreaIds;
    }

    public Map<Integer, Integer> getSwarmAeonPoints() {
        if (swarmAeonPoints == null) swarmAeonPoints = new LinkedHashMap<>();
        return swarmAeonPoints;
    }

    public Set<Integer> getEnabledSwarmTalentIds() {
        if (enabledSwarmTalentIds == null) enabledSwarmTalentIds = new LinkedHashSet<>();
        return enabledSwarmTalentIds;
    }

    public Set<Integer> getUnlockedSwarmStoryIds() {
        if (unlockedSwarmStoryIds == null) unlockedSwarmStoryIds = new LinkedHashSet<>();
        return unlockedSwarmStoryIds;
    }

    public Set<Integer> getFinishedSwarmSubStoryIds() {
        if (finishedSwarmSubStoryIds == null) finishedSwarmSubStoryIds = new LinkedHashSet<>();
        return finishedSwarmSubStoryIds;
    }

    public Map<Integer, Integer> getAeonTalkCounts() {
        if (aeonTalkCounts == null) aeonTalkCounts = new LinkedHashMap<>();
        return aeonTalkCounts;
    }

    public Set<Integer> getUnlockedNousAreaIds() {
        if (unlockedNousAreaIds == null) unlockedNousAreaIds = new LinkedHashSet<>(List.of(301, 302, 303, 401));
        return unlockedNousAreaIds;
    }

    public Set<Integer> getClearedNousAreaIds() {
        if (clearedNousAreaIds == null) clearedNousAreaIds = new LinkedHashSet<>();
        return clearedNousAreaIds;
    }

    public Set<Integer> getUnlockedNousDiceBranches() {
        if (unlockedNousDiceBranches == null) unlockedNousDiceBranches = new LinkedHashSet<>();
        return unlockedNousDiceBranches;
    }

    public Map<Integer, List<Integer>> getCustomDiceFaces() {
        if (customDiceFaces == null) customDiceFaces = new LinkedHashMap<>();
        return customDiceFaces;
    }

    public Set<Integer> getEnabledNousTalentIds() {
        if (enabledNousTalentIds == null) enabledNousTalentIds = new LinkedHashSet<>();
        return enabledNousTalentIds;
    }

    public Set<Integer> getUnlockedNousConundrums() {
        if (unlockedNousConundrums == null) unlockedNousConundrums = new LinkedHashSet<>();
        return unlockedNousConundrums;
    }

    public Map<Integer, Integer> getNousMainStoryStatus() {
        if (nousMainStoryStatus == null) nousMainStoryStatus = new LinkedHashMap<>();
        return nousMainStoryStatus;
    }

    public Set<Integer> getFinishedNousSubStoryIds() {
        if (finishedNousSubStoryIds == null) finishedNousSubStoryIds = new LinkedHashSet<>();
        return finishedNousSubStoryIds;
    }
}
