package emu.lunarcore.game.challenge.horiz;

import java.util.*;

import dev.morphia.annotations.Entity;
import emu.lunarcore.util.Position;

/** Morphia-persisted per-player ChallengeHoriz state (active run, last setup, group histories). */
@Entity(useDiscriminator = false)
public class ChallengeHorizProgress {
    public int schemaVersion = 1;
    public Run run;
    public LastSetup lastSetup;
    public List<GroupHistory> histories = new ArrayList<>();
    public boolean assistFlag;

    public GroupHistory history(int groupId) {
        normalize();
        for (var h : histories) {
            if (h != null && h.groupId == groupId) return h;
        }
        return null;
    }

    public GroupHistory getOrCreateHistory(int groupId) {
        var h = history(groupId);
        if (h == null) {
            h = new GroupHistory();
            h.groupId = groupId;
            histories.add(h);
        }
        return h;
    }

    public void normalize() {
        if (histories == null) histories = new ArrayList<>();
        if (run != null) run.normalize();
        if (lastSetup != null) lastSetup.normalize();
        for (var h : histories) if (h != null) h.normalize();
    }

    @Entity(useDiscriminator = false)
    public static class AvatarRef {
        public int id;
        public int avatarType = 3; // 3=FORMAL, 6=ENHANCED
        public int assistUid;

        public AvatarRef() {}
        public AvatarRef(int id, int avatarType, int assistUid) {
            this.id = id;
            this.avatarType = avatarType;
            this.assistUid = assistUid;
        }

        public AvatarRef copy() { return new AvatarRef(id, avatarType, assistUid); }

        public boolean sameAvatar(AvatarRef other) {
            return other != null && this.id == other.id && this.assistUid == other.assistUid;
        }
    }

    @Entity(useDiscriminator = false)
    public static class RelicAffixSnapshot {
        public int affixId;
        public int cnt;
        public int step;

        public RelicAffixSnapshot() {}
        public RelicAffixSnapshot(int affixId, int cnt, int step) {
            this.affixId = affixId;
            this.cnt = cnt;
            this.step = step;
        }

        public RelicAffixSnapshot copy() { return new RelicAffixSnapshot(affixId, cnt, step); }
    }

    @Entity(useDiscriminator = false)
    public static class RelicSnapshot {
        public int slot;
        public int uniqueId;
        public int tid;
        public int level;
        public int mainAffixId;
        public List<RelicAffixSnapshot> subAffixes = new ArrayList<>();

        public RelicSnapshot copy() {
            var c = new RelicSnapshot();
            c.slot = slot;
            c.uniqueId = uniqueId;
            c.tid = tid;
            c.level = level;
            c.mainAffixId = mainAffixId;
            if (subAffixes != null) for (var a : subAffixes) if (a != null) c.subAffixes.add(a.copy());
            return c;
        }
    }

    @Entity(useDiscriminator = false)
    public static class AvatarSnapshot {
        public int avatarId;
        public int avatarType = 3;
        public int slot;
        public int level;
        public int skinId;
        public int equipUniqueId;
        public int equipTid;
        public int equipLevel;
        public int equipPromotion;
        public int equipRank;
        public List<RelicSnapshot> relics = new ArrayList<>();

        public AvatarSnapshot copy() {
            var c = new AvatarSnapshot();
            c.avatarId = avatarId;
            c.avatarType = avatarType;
            c.slot = slot;
            c.level = level;
            c.skinId = skinId;
            c.equipUniqueId = equipUniqueId;
            c.equipTid = equipTid;
            c.equipLevel = equipLevel;
            c.equipPromotion = equipPromotion;
            c.equipRank = equipRank;
            if (relics != null) for (var r : relics) if (r != null) c.relics.add(r.copy());
            return c;
        }
    }

    @Entity(useDiscriminator = false)
    public static class NodePlan {
        public int nodeId;
        public List<AvatarRef> lineup = new ArrayList<>();

        public NodePlan() {}
        public NodePlan(int nodeId, List<AvatarRef> lineup) {
            this.nodeId = nodeId;
            if (lineup != null) for (var a : lineup) if (a != null) this.lineup.add(a.copy());
        }

        public NodePlan copy() { return new NodePlan(nodeId, lineup); }
    }

    @Entity(useDiscriminator = false)
    public static class NodeResult {
        public int nodeId;
        public int endStatus;
        public boolean regularFinished;
        public boolean colorFinished;
        public int regularProgress;
        public int colorProgress;
        public AvatarRef mvp;
        public List<AvatarSnapshot> lineup = new ArrayList<>();

        public NodeResult copy() {
            var c = new NodeResult();
            c.nodeId = nodeId;
            c.endStatus = endStatus;
            c.regularFinished = regularFinished;
            c.colorFinished = colorFinished;
            c.regularProgress = regularProgress;
            c.colorProgress = colorProgress;
            c.mvp = mvp == null ? null : mvp.copy();
            if (lineup != null) for (var a : lineup) if (a != null) c.lineup.add(a.copy());
            return c;
        }
    }

    @Entity(useDiscriminator = false)
    public static class PendingBuff {
        public int refreshLeft;
        public List<AvatarRef> candidates = new ArrayList<>();

        public PendingBuff copy() {
            var c = new PendingBuff();
            c.refreshLeft = refreshLeft;
            if (candidates != null) for (var a : candidates) if (a != null) c.candidates.add(a.copy());
            return c;
        }
    }

    @Entity(useDiscriminator = false)
    public static class PendingNodeSettle {
        public int nodeId;
        public NodeResult oldResult;
        public NodeResult newResult;

        public PendingNodeSettle copy() {
            var c = new PendingNodeSettle();
            c.nodeId = nodeId;
            c.oldResult = oldResult == null ? null : oldResult.copy();
            c.newResult = newResult == null ? null : newResult.copy();
            return c;
        }
    }

    @Entity(useDiscriminator = false)
    public static class ActorState {
        public int id;
        public int hp;
        public int sp;

        public ActorState() {}
        public ActorState(int id, int hp, int sp) { this.id = id; this.hp = hp; this.sp = sp; }
    }

    @Entity(useDiscriminator = false)
    public static class Run {
        public boolean active;
        public int groupId;
        public int mapId;
        public int refreshLeft;
        public int buffTriggerCount;
        public int statA;
        public int statB;
        public List<AvatarRef> squad = new ArrayList<>();
        public List<AvatarRef> buffedAvatars = new ArrayList<>();
        public PendingBuff pendingBuff;
        public List<NodePlan> nodePlans = new ArrayList<>();
        public List<NodeResult> nodeResults = new ArrayList<>();

        // Active arena state (inside P30150_F30150001)
        public boolean inNode;
        public int activeNodeId;
        public int activeMazeId;
        public List<AvatarRef> activeLineup = new ArrayList<>();
        public List<Long> defeated = new ArrayList<>();
        public PendingNodeSettle pendingNodeSettle;
        public int returnEntryId;
        public Position returnPos = new Position();
        public Position returnRot = new Position();
        public int returnExtraLineup;
        public Position startPos = new Position();
        public Position startRot = new Position();
        public int savedMp;
        public List<ActorState> actors = new ArrayList<>();

        public void normalize() {
            if (squad == null) squad = new ArrayList<>();
            if (buffedAvatars == null) buffedAvatars = new ArrayList<>();
            if (nodePlans == null) nodePlans = new ArrayList<>();
            if (nodeResults == null) nodeResults = new ArrayList<>();
            if (activeLineup == null) activeLineup = new ArrayList<>();
            if (defeated == null) defeated = new ArrayList<>();
            if (returnPos == null) returnPos = new Position();
            if (returnRot == null) returnRot = new Position();
            if (startPos == null) startPos = new Position();
            if (startRot == null) startRot = new Position();
            if (actors == null) actors = new ArrayList<>();
        }

        public NodeResult result(int nodeId) {
            for (var r : nodeResults) if (r != null && r.nodeId == nodeId) return r;
            return null;
        }

        public void putResult(NodeResult res) {
            nodeResults.removeIf(r -> r == null || r.nodeId == res.nodeId);
            nodeResults.add(res);
        }

        public NodePlan plan(int nodeId) {
            for (var p : nodePlans) if (p != null && p.nodeId == nodeId) return p;
            return null;
        }

        public void putPlan(NodePlan plan) {
            nodePlans.removeIf(p -> p == null || p.nodeId == plan.nodeId);
            nodePlans.add(plan);
        }

        public Set<Integer> clearedNodeIds() {
            var set = new LinkedHashSet<Integer>();
            for (var r : nodeResults) {
                if (r != null && r.regularFinished) set.add(r.nodeId);
            }
            return set;
        }
    }

    @Entity(useDiscriminator = false)
    public static class LastSetup {
        public int groupId;
        public int mapId;
        public List<AvatarRef> squad = new ArrayList<>();

        public void normalize() {
            if (squad == null) squad = new ArrayList<>();
        }
    }

    @Entity(useDiscriminator = false)
    public static class HardRecord {
        public int mapId;
        public int challengeTimes;
        public List<NodeResult> nodes = new ArrayList<>();

        public void normalize() {
            if (nodes == null) nodes = new ArrayList<>();
        }
    }

    @Entity(useDiscriminator = false)
    public static class GroupHistory {
        public int groupId;
        public int regularStarCount;
        public int colorStarCount;
        public boolean permanentBadgeGot;
        public boolean limitedBadgeGot;
        public List<Integer> takenRegularStars = new ArrayList<>();
        public List<Integer> takenColorStars = new ArrayList<>();
        public List<HardRecord> hardRecords = new ArrayList<>();

        public void normalize() {
            if (takenRegularStars == null) takenRegularStars = new ArrayList<>();
            if (takenColorStars == null) takenColorStars = new ArrayList<>();
            if (hardRecords == null) hardRecords = new ArrayList<>();
            for (var hr : hardRecords) if (hr != null) hr.normalize();
        }

        public HardRecord getOrCreateHardRecord(int mapId) {
            normalize();
            for (var hr : hardRecords) {
                if (hr != null && hr.mapId == mapId) return hr;
            }
            var hr = new HardRecord();
            hr.mapId = mapId;
            hardRecords.add(hr);
            return hr;
        }
    }
}
