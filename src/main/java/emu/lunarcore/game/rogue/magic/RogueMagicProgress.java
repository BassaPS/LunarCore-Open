package emu.lunarcore.game.rogue.magic;

import java.util.*;

import dev.morphia.annotations.Entity;
import lombok.Getter;
import lombok.Setter;

/**
 * Persisted player progression for Simulated Universe: Unknowable Domain (RogueMagic).
 */
@Getter
@Setter
@Entity(useDiscriminator = false)
public class RogueMagicProgress {
    private Set<Integer> clearedAreaIds = new LinkedHashSet<>();
    private Set<Integer> enabledTalentIds = new LinkedHashSet<>();
    private boolean autoDressInUnit = true;
    private int totalClearedRuns;
    private int talentPoints;
    private ActiveRun run;

    @Getter
    @Setter
    @Entity(useDiscriminator = false)
    public static class ActiveRun {
        private int areaId;
        private int branchId;
        private int curLayerIndex;
        private int curLayerId;
        private int curRoomId;
        private int coin = 200;
        private List<Integer> layerIds = new ArrayList<>();
        private List<Integer> visitedRoomIds = new ArrayList<>();
        private List<Integer> lineupAvatarIds = new ArrayList<>();
        private List<Integer> trialAvatarIds = new ArrayList<>();
        private List<ScepterState> scepters = new ArrayList<>();
        private List<UnitState> bagUnits = new ArrayList<>();

        public void normalize() {
            if (layerIds == null) layerIds = new ArrayList<>();
            if (visitedRoomIds == null) visitedRoomIds = new ArrayList<>();
            if (lineupAvatarIds == null) lineupAvatarIds = new ArrayList<>();
            if (trialAvatarIds == null) trialAvatarIds = new ArrayList<>();
            if (scepters == null) scepters = new ArrayList<>();
            if (bagUnits == null) bagUnits = new ArrayList<>();
            for (var s : scepters) s.normalize();
        }
    }

    @Getter
    @Setter
    @Entity(useDiscriminator = false)
    public static class ScepterState {
        private int scepterId;
        private int level = 1;
        private Map<Integer, Integer> slotUnitIds = new LinkedHashMap<>();

        public void normalize() {
            if (slotUnitIds == null) slotUnitIds = new LinkedHashMap<>();
        }
    }

    @Getter
    @Setter
    @Entity(useDiscriminator = false)
    public static class UnitState {
        private int unitId;
        private int level = 1;
    }

    public void normalize() {
        if (clearedAreaIds == null) clearedAreaIds = new LinkedHashSet<>();
        if (enabledTalentIds == null) enabledTalentIds = new LinkedHashSet<>();
        if (run != null) run.normalize();
    }
}
