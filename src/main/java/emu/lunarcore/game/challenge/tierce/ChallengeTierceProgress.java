package emu.lunarcore.game.challenge.tierce;

import java.util.ArrayList;
import java.util.List;
import dev.morphia.annotations.Entity;
import emu.lunarcore.util.Position;

/** Additive owned progress; ordinary two-stage Challenge records are never reused. */
@Entity(useDiscriminator = false)
public final class ChallengeTierceProgress {
    public int schemaVersion = 1;
    public List<History> histories = new ArrayList<>();
    // A pending grant resumes from per-document receipts; ordinary star masks stay separate.
    public List<RewardClaim> rewardClaims = new ArrayList<>();
    public Run run;
    public History history(int id) { return histories.stream().filter(h -> h.challengeId == id).findFirst().orElse(null); }
    public static List<Stage> emptyStages() { var result = new ArrayList<Stage>(); for (int i = 0; i < 3; i++) result.add(new Stage()); return result; }

    @Entity(useDiscriminator = false)
    public static final class RewardClaim {
        public int groupId, challengeId, rewardId;
        public boolean complete;
        public List<RewardItem> items = new ArrayList<>();
    }
    @Entity(useDiscriminator = false)
    public static final class RewardItem {
        public int id, count;
        public RewardItem() {}
        public RewardItem(int id, int count) { this.id = id; this.count = count; }
    }

    @Entity(useDiscriminator = false)
    public static final class History {
        public int challengeId;
        public List<Stage> stages = emptyStages();
        public List<Stage> editors = emptyStages();
        public List<Integer> finishedTargets = new ArrayList<>();
        public boolean passed;
        public boolean badgeObtained;
        public boolean clearRewardGranted;
    }
    @Entity(useDiscriminator = false)
    public static final class Run {
        public int challengeId, stageIndex, savedMp;
        public boolean active = true, singleStage, stageComplete, failed, confirmed;
        public List<Stage> stages = emptyStages();
        public List<Long> defeated = new ArrayList<>();
        public List<Actor> actors = new ArrayList<>();
        public int returnEntryId, returnExtraLineup;
        public Position returnPos = new Position(), returnRot = new Position();
        public Position startPos = new Position(), startRot = new Position();
    }
    @Entity(useDiscriminator = false)
    public static final class Stage {
        public List<Integer> roster = new ArrayList<>();
        public int buffId, score, cycles, deaths, endStatus, lastBattleEndStatus;
        public boolean cleared;
        public List<Target> targets = new ArrayList<>();
        public Stage copy() {
            var result = new Stage(); result.roster = new ArrayList<>(roster); result.buffId = buffId;
            result.score = score; result.cycles = cycles; result.deaths = deaths; result.endStatus = endStatus; result.lastBattleEndStatus = lastBattleEndStatus; result.cleared = cleared;
            for (var target : targets) result.targets.add(new Target(target.id, target.progress, target.total));
            return result;
        }
    }
    @Entity(useDiscriminator = false)
    public static final class Target {
        public int id, progress, total;
        public Target() {}
        public Target(int id, int progress, int total) { this.id = id; this.progress = progress; this.total = total; }
    }
    @Entity(useDiscriminator = false)
    public static final class Actor {
        public int id, hp, sp;
        public Actor() {}
        public Actor(int id, int hp, int sp) { this.id = id; this.hp = hp; this.sp = sp; }
    }
}
