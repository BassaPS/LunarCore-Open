package emu.lunarcore.game.mission;

import dev.morphia.annotations.Entity;
import java.util.*;

/** Persisted per-player story/mission state. Defaults to disabled for existing players so free-play unlocks remain intact. */
@Entity(useDiscriminator = false)
public class MissionProgress {
    public int schemaVersion = 2;
    public boolean missionEnabled = false;
    public int trackMissionId = 0;
    public int curStoryLineId = 0;
    public Set<Integer> acceptedMainMissionIds = new LinkedHashSet<>();
    public Set<Integer> finishedMainMissionIds = new LinkedHashSet<>();
    public Set<Integer> finishedSubMissionIds = new LinkedHashSet<>();
    public Map<Integer, Integer> subMissionProgress = new TreeMap<>();
    public Set<Integer> claimedMainMissionRewardIds = new LinkedHashSet<>();
    public Set<Integer> finishedStoryLineIds = new LinkedHashSet<>();

    // Plot, First-Talk NPCs, MainMission custom values, and Story Raids
    public Set<Integer> finishedPlotIds = new LinkedHashSet<>();
    public Set<Integer> finishedFirstTalkNpcIds = new LinkedHashSet<>();
    public Set<Integer> finishedFirstTalkPerformanceIds = new LinkedHashSet<>();
    public Map<Integer, Map<String, Integer>> mainMissionCustomValues = new LinkedHashMap<>();
    public Set<Integer> finishedRaidIds = new LinkedHashSet<>();
    public int activeRaidId = 0;
    public int activeRaidWorldLevel = 0;
    public Map<Integer, Integer> raidTargetProgress = new LinkedHashMap<>();

    public void normalize() {
        if (acceptedMainMissionIds == null) acceptedMainMissionIds = new LinkedHashSet<>();
        if (finishedMainMissionIds == null) finishedMainMissionIds = new LinkedHashSet<>();
        if (finishedSubMissionIds == null) finishedSubMissionIds = new LinkedHashSet<>();
        if (subMissionProgress == null) subMissionProgress = new TreeMap<>();
        if (claimedMainMissionRewardIds == null) claimedMainMissionRewardIds = new LinkedHashSet<>();
        if (finishedStoryLineIds == null) finishedStoryLineIds = new LinkedHashSet<>();
        if (finishedPlotIds == null) finishedPlotIds = new LinkedHashSet<>();
        if (finishedFirstTalkNpcIds == null) finishedFirstTalkNpcIds = new LinkedHashSet<>();
        if (finishedFirstTalkPerformanceIds == null) finishedFirstTalkPerformanceIds = new LinkedHashSet<>();
        if (mainMissionCustomValues == null) mainMissionCustomValues = new LinkedHashMap<>();
        if (finishedRaidIds == null) finishedRaidIds = new LinkedHashSet<>();
        if (raidTargetProgress == null) raidTargetProgress = new LinkedHashMap<>();
    }
}
