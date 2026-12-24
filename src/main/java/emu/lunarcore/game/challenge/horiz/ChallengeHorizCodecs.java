package emu.lunarcore.game.challenge.horiz;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;

import emu.lunarcore.game.challenge.horiz.ChallengeHorizProgress.*;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.server.packet.NativeItemList4752;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;
import us.hebi.quickbuf.RepeatedByte;

/** Exact OSBETAWin4.8.51 wire codecs for ChallengeHoriz (block 10800..10860). */
public final class ChallengeHorizCodecs {
    private ChallengeHorizCodecs() {}

    // --- Decoded request records ---

    public record SquadMemberReq(AvatarRef avatar, int score) {}
    public record StartRunReq(int groupId, int mapId, List<SquadMemberReq> squad) {}
    public record ReplaceSquadReq(List<SquadMemberReq> squad) {}
    public record SetNodeLineupReq(NodePlan plan) {}
    public record CheckNodeStartReq(int nodeId, NodePlan plan) {}
    public record StartNodeReq(int nodeId, NodePlan plan) {}
    public record RollbackNodeReq(List<Integer> nodeIds) {}
    public record TakeStarRewardReq(int groupId, int rewardLineGroupId) {}
    public record ChooseAvatarBuffReq(AvatarRef avatar) {}
    public record SubmitPendingNodeReq(boolean isOverride) {}
    public record GetFriendHistoryReq(int uid, int groupId) {}
    public record ReportAssistReq(boolean flag) {}
    public record StarRewardBundle(int starCount, List<GameItem> items) {}

    // --- Request decoders ---

    public static StartRunReq decodeStartRun(byte[] data) throws IOException {
        int groupId = 0, mapId = 0;
        var squad = new ArrayList<SquadMemberReq>();
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            int tag;
            while ((tag = in.readTag()) != 0) {
                switch (tag) {
                    case (2 << 3) -> mapId = in.readUInt32();
                    case (5 << 3) | 2 -> squad.add(decodeSquadMember(readBytes(in)));
                    case (6 << 3) -> groupId = in.readUInt32();
                    default -> in.skipField(tag);
                }
            }
        }
        return new StartRunReq(groupId, mapId, squad);
    }

    public static ReplaceSquadReq decodeReplaceSquad(byte[] data) throws IOException {
        var squad = new ArrayList<SquadMemberReq>();
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            int tag;
            while ((tag = in.readTag()) != 0) {
                if (tag == ((1 << 3) | 2)) squad.add(decodeSquadMember(readBytes(in)));
                else in.skipField(tag);
            }
        }
        return new ReplaceSquadReq(squad);
    }

    public static SetNodeLineupReq decodeSetNodeLineup(byte[] data) throws IOException {
        NodePlan plan = null;
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            int tag;
            while ((tag = in.readTag()) != 0) {
                if (tag == ((3 << 3) | 2)) plan = decodeNodePlan(readBytes(in));
                else in.skipField(tag);
            }
        }
        return new SetNodeLineupReq(plan);
    }

    public static CheckNodeStartReq decodeCheckNodeStart(byte[] data) throws IOException {
        int nodeId = 0;
        NodePlan plan = null;
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            int tag;
            while ((tag = in.readTag()) != 0) {
                switch (tag) {
                    case (9 << 3) -> nodeId = in.readUInt32();
                    case (15 << 3) | 2 -> plan = decodeNodePlan(readBytes(in));
                    default -> in.skipField(tag);
                }
            }
        }
        return new CheckNodeStartReq(nodeId, plan);
    }

    public static StartNodeReq decodeStartNode(byte[] data) throws IOException {
        int nodeId = 0;
        NodePlan plan = null;
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            int tag;
            while ((tag = in.readTag()) != 0) {
                switch (tag) {
                    case (4 << 3) | 2 -> plan = decodeNodePlan(readBytes(in));
                    case (14 << 3) -> nodeId = in.readUInt32();
                    default -> in.skipField(tag);
                }
            }
        }
        return new StartNodeReq(nodeId, plan);
    }

    public static RollbackNodeReq decodeRollbackNode(byte[] data) throws IOException {
        var ids = new ArrayList<Integer>();
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            int tag;
            while ((tag = in.readTag()) != 0) {
                if (tag == (5 << 3)) {
                    ids.add(in.readUInt32());
                } else if (tag == ((5 << 3) | 2)) {
                    var packed = ProtoSource.newInstance(readBytes(in));
                    while (!packed.isAtEnd()) ids.add(packed.readUInt32());
                } else {
                    in.skipField(tag);
                }
            }
        }
        return new RollbackNodeReq(ids);
    }

    public static TakeStarRewardReq decodeTakeStarReward(byte[] data) throws IOException {
        int groupId = 0, rewardLineGroupId = 0;
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            int tag;
            while ((tag = in.readTag()) != 0) {
                switch (tag) {
                    case (9 << 3) -> rewardLineGroupId = in.readUInt32();
                    case (14 << 3) -> groupId = in.readUInt32();
                    default -> in.skipField(tag);
                }
            }
        }
        return new TakeStarRewardReq(groupId, rewardLineGroupId);
    }

    public static ChooseAvatarBuffReq decodeChooseAvatarBuff(byte[] data) throws IOException {
        AvatarRef avatar = null;
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            int tag;
            while ((tag = in.readTag()) != 0) {
                if (tag == ((6 << 3) | 2)) avatar = decodeAvatarLineup(readBytes(in));
                else in.skipField(tag);
            }
        }
        return new ChooseAvatarBuffReq(avatar);
    }

    public static SubmitPendingNodeReq decodeSubmitPendingNode(byte[] data) throws IOException {
        boolean isOverride = false;
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            int tag;
            while ((tag = in.readTag()) != 0) {
                if (tag == (6 << 3)) isOverride = in.readBool();
                else in.skipField(tag);
            }
        }
        return new SubmitPendingNodeReq(isOverride);
    }

    public static GetFriendHistoryReq decodeGetFriendHistory(byte[] data) throws IOException {
        int uid = 0, groupId = 0;
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            int tag;
            while ((tag = in.readTag()) != 0) {
                switch (tag) {
                    case (6 << 3) -> uid = in.readUInt32();
                    case (12 << 3) -> groupId = in.readUInt32();
                    default -> in.skipField(tag);
                }
            }
        }
        return new GetFriendHistoryReq(uid, groupId);
    }

    public static ReportAssistReq decodeReportAssist(byte[] data) throws IOException {
        boolean flag = false;
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            int tag;
            while ((tag = in.readTag()) != 0) {
                if (tag == (9 << 3)) flag = in.readBool();
                else in.skipField(tag);
            }
        }
        return new ReportAssistReq(flag);
    }

    private static SquadMemberReq decodeSquadMember(byte[] data) throws IOException {
        int score = 0;
        AvatarRef avatar = null;
        var in = ProtoSource.newInstance(data);
        int tag;
        while ((tag = in.readTag()) != 0) {
            switch (tag) {
                case (9 << 3) -> score = in.readUInt32();
                case (10 << 3) | 2 -> avatar = decodeAvatarLineup(readBytes(in));
                default -> in.skipField(tag);
            }
        }
        return new SquadMemberReq(avatar, score);
    }

    private static NodePlan decodeNodePlan(byte[] data) throws IOException {
        var plan = new NodePlan();
        var in = ProtoSource.newInstance(data);
        int tag;
        while ((tag = in.readTag()) != 0) {
            switch (tag) {
                case (5 << 3) | 2 -> {
                    var ref = decodeAvatarLineup(readBytes(in));
                    if (ref != null && ref.id > 0) plan.lineup.add(ref);
                }
                case (6 << 3) -> plan.nodeId = in.readUInt32();
                default -> in.skipField(tag);
            }
        }
        return plan;
    }

    private static AvatarRef decodeAvatarLineup(byte[] data) throws IOException {
        int id = 0, type = 3, assistUid = 0;
        var in = ProtoSource.newInstance(data);
        int tag;
        while ((tag = in.readTag()) != 0) {
            switch (tag) {
                case (7 << 3) -> assistUid = in.readUInt32();
                case (11 << 3) -> type = in.readEnum();
                case (12 << 3) -> id = in.readUInt32();
                default -> in.skipField(tag);
            }
        }
        return new AvatarRef(id, type == 0 ? 3 : type, assistUid);
    }

    // --- Response encoders ---

    /** DBPPOFOBJAB (10847): 1=lastSetup, 6=rep GroupSummary, 7=curGroupHistory, 11=retcode, 14=run */
    public static byte[] encodeGetDataScRsp(int retcode, LastSetup lastSetup, List<GroupHistory> allHistories, GroupHistory curHistory, Run activeRun) {
        return build(out -> {
            if (lastSetup != null && lastSetup.groupId > 0) {
                writeMsg(out, 1, encodeLastSetup(lastSetup));
            }
            if (allHistories != null) {
                for (var h : allHistories) {
                    if (h != null && h.groupId > 0) writeMsg(out, 6, encodeGroupSummary(h));
                }
            }
            if (curHistory != null && curHistory.groupId > 0) {
                writeMsg(out, 7, encodeGroupHistory(curHistory));
            }
            if (retcode != 0) out.writeUInt32(11, retcode);
            if (activeRun != null && activeRun.active) {
                writeMsg(out, 14, encodeRun(activeRun));
            }
        });
    }

    /** MEEDKOKCPPK (10851): 10=retcode, 12=curNode */
    public static byte[] encodeGetCurScRsp(int retcode, Run activeRun) {
        return build(out -> {
            if (retcode != 0) out.writeUInt32(10, retcode);
            if (activeRun != null && activeRun.active && activeRun.inNode && activeRun.activeNodeId > 0) {
                writeMsg(out, 12, encodeCurNode(activeRun));
            }
        });
    }

    /** IAMLEAKDNBJ (10860): 7=run, 14=retcode */
    public static byte[] encodeStartRunScRsp(int retcode, Run run) {
        return build(out -> {
            if (retcode == 0 && run != null && run.active) writeMsg(out, 7, encodeRun(run));
            if (retcode != 0) out.writeUInt32(14, retcode);
        });
    }

    /** NOLCKCDFBFC (10823): 1=retcode, 8=run */
    public static byte[] encodeReplaceSquadScRsp(int retcode, Run run) {
        return build(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            if (retcode == 0 && run != null && run.active) writeMsg(out, 8, encodeRun(run));
        });
    }

    /** DNGHKMOFKIL (10853): 12=retcode */
    public static byte[] encodeSetNodeLineupScRsp(int retcode) {
        return encodeRetcodeOnly(12, retcode);
    }

    /** GBIHKKHJLID (10841): 6=retcode, 14=repeated uint32 conflictNodeIds */
    public static byte[] encodeCheckNodeStartScRsp(int retcode, Collection<Integer> conflictNodeIds) {
        return build(out -> {
            if (retcode != 0) out.writeUInt32(6, retcode);
            writePackedUInt32(out, 14, conflictNodeIds);
        });
    }

    /** ONNGDFEBMCC (10858): 5=retcode, 7=curNode */
    public static byte[] encodeStartNodeScRsp(int retcode, Run run) {
        return build(out -> {
            if (retcode != 0) out.writeUInt32(5, retcode);
            if (retcode == 0 && run != null && run.active && run.inNode) writeMsg(out, 7, encodeCurNode(run));
        });
    }

    /** DIDOIEBPELO (10802): 2=retcode */
    public static byte[] encodeLeaveNodeScRsp(int retcode) {
        return encodeRetcodeOnly(2, retcode);
    }

    /** CELLJKMDOGK (10817): 5=retcode, 12=run */
    public static byte[] encodeRestartRunScRsp(int retcode, Run run) {
        return build(out -> {
            if (retcode != 0) out.writeUInt32(5, retcode);
            if (retcode == 0 && run != null && run.active) writeMsg(out, 12, encodeRun(run));
        });
    }

    /** PABCPKKIFNH (10826): 2=retcode */
    public static byte[] encodeRollbackNodeScRsp(int retcode) {
        return encodeRetcodeOnly(2, retcode);
    }

    /** FIBLLHIIDCG (10828): 10=retcode */
    public static byte[] encodeFinishRunScRsp(int retcode) {
        return encodeRetcodeOnly(10, retcode);
    }

    /** ABPOKALGEBJ (10811): 3=retcode, 4=repeated OCCDNAKGKIP(3=star_count, 9=ItemList) */
    public static byte[] encodeTakeStarRewardScRsp(int retcode, List<StarRewardBundle> bundles) {
        return build(out -> {
            if (retcode != 0) out.writeUInt32(3, retcode);
            if (bundles != null) {
                for (var b : bundles) {
                    byte[] entry = build(sub -> {
                        if (b.starCount() > 0) sub.writeUInt32(3, b.starCount());
                        NativeItemList4752.writeField(sub, 9, b.items());
                    });
                    writeMsg(out, 4, entry);
                }
            }
        });
    }

    /** PJKIBPLJBFP (10812): 4=retcode, 10=run */
    public static byte[] encodeChooseAvatarBuffScRsp(int retcode, Run run) {
        return build(out -> {
            if (retcode != 0) out.writeUInt32(4, retcode);
            if (retcode == 0 && run != null && run.active) writeMsg(out, 10, encodeRun(run));
        });
    }

    /** NJONCJPPHJN (10829): 12=refreshLeft, 13=retcode, 15=pendingBuff */
    public static byte[] encodeRefreshAvatarBuffScRsp(int retcode, int refreshLeft, PendingBuff pendingBuff) {
        return build(out -> {
            if (refreshLeft > 0) out.writeUInt32(12, refreshLeft);
            if (retcode != 0) out.writeUInt32(13, retcode);
            if (retcode == 0 && pendingBuff != null) writeMsg(out, 15, encodePendingBuff(pendingBuff));
        });
    }

    /** HJDACBGEOJB (10819): 8=retcode */
    public static byte[] encodeSubmitPendingNodeScRsp(int retcode) {
        return encodeRetcodeOnly(8, retcode);
    }

    /** MPCNKPFOOLI (10824): 3=retcode, 4=GroupHistory, 8=uid */
    public static byte[] encodeGetFriendHistoryScRsp(int retcode, int uid, GroupHistory history) {
        return build(out -> {
            if (retcode != 0) out.writeUInt32(3, retcode);
            if (history != null && history.groupId > 0) writeMsg(out, 4, encodeGroupHistory(history));
            if (uid > 0) out.writeUInt32(8, uid);
        });
    }

    /** LNOGBIMEJED (10844): 2=rep JGMOGANJDAM, 3=retcode */
    public static byte[] encodeGetAssistAvatarsScRsp(int retcode) {
        return encodeRetcodeOnly(3, retcode);
    }

    /** CJCPIFJJGLB (10834): 4=retcode, 5=rep AFGBBICDBHH, 8=left_times */
    public static byte[] encodeGetAssistRecordsScRsp(int retcode, int leftTimes) {
        return build(out -> {
            if (retcode != 0) out.writeUInt32(4, retcode);
            if (leftTimes > 0) out.writeUInt32(8, leftTimes);
        });
    }

    /** HFICNKIEDKE (10843): 14=retcode */
    public static byte[] encodeReportAssistScRsp(int retcode) {
        return encodeRetcodeOnly(14, retcode);
    }

    // --- SyncNotify (10836 FACOPPPLNFC) oneof encoders ---

    /** 1 = FINPJAMIPCD (RunFinished: 4=group_id, 11=mapId) */
    public static byte[] encodeSyncRunFinished(int groupId, int mapId) {
        return build(out -> writeMsg(out, 1, build(sub -> {
            if (groupId > 0) sub.writeUInt32(4, groupId);
            if (mapId > 0) sub.writeUInt32(11, mapId);
        })));
    }

    /** 2 = IFFFOEPGGIA (Run) */
    public static byte[] encodeSyncRun(Run run) {
        return build(out -> writeMsg(out, 2, encodeRun(run)));
    }

    /** 5 = IDINBKGNDFG (GroupHistory) */
    public static byte[] encodeSyncHistory(GroupHistory history) {
        return build(out -> writeMsg(out, 5, encodeGroupHistory(history)));
    }

    /** 7 = HHOJCPOJJBM (NodeSettled: 10=BNEPFBFCABL) */
    public static byte[] encodeSyncNodeSettled(NodeResult result) {
        return build(out -> writeMsg(out, 7, build(sub -> writeMsg(sub, 10, encodeNodeResult(result)))));
    }

    /** 9 = EDPCIOHIOHE (NodeCleared: 7=packed nodeIds) */
    public static byte[] encodeSyncNodeCleared(Collection<Integer> nodeIds) {
        return build(out -> writeMsg(out, 9, build(sub -> writePackedUInt32(sub, 7, nodeIds))));
    }

    /** 10 = KJKLINAGHGD (PendingNode) */
    public static byte[] encodeSyncPendingNode(PendingNodeSettle pending) {
        return build(out -> writeMsg(out, 10, encodePendingNode(pending)));
    }

    /** 11 = GFJNEGKELKB (NodePlanCleared: 13=packed nodeIds) */
    public static byte[] encodeSyncNodePlanCleared(Collection<Integer> nodeIds) {
        return build(out -> writeMsg(out, 11, build(sub -> writePackedUInt32(sub, 13, nodeIds))));
    }

    /** 15 = HLLDNDGBOOA (PendingAvatarBuff) */
    public static byte[] encodeSyncPendingAvatarBuff(PendingBuff pendingBuff) {
        return build(out -> writeMsg(out, 15, encodePendingBuff(pendingBuff)));
    }

    // --- Submessage encoders ---

    private static byte[] encodeRun(Run run) {
        return build(out -> {
            if (run.refreshLeft > 0) out.writeUInt32(1, run.refreshLeft);
            if (run.nodePlans != null) {
                for (var p : run.nodePlans) if (p != null && p.nodeId > 0) writeMsg(out, 2, encodeNodePlan(p));
            }
            if (run.nodeResults != null) {
                for (var r : run.nodeResults) if (r != null && r.nodeId > 0) writeMsg(out, 3, encodeNodeResult(r));
            }
            if (run.squad != null) {
                for (var a : run.squad) if (a != null && a.id > 0) writeMsg(out, 4, encodeAvatarLineup(a));
            }
            if (run.buffTriggerCount > 0) out.writeUInt32(9, run.buffTriggerCount);
            if (run.groupId > 0) out.writeUInt32(10, run.groupId);
            if (run.mapId > 0) out.writeUInt32(11, run.mapId);
            if (run.buffedAvatars != null) {
                for (var a : run.buffedAvatars) if (a != null && a.id > 0) writeMsg(out, 13, encodeAvatarLineup(a));
            }
            if (run.statA > 0 || run.statB > 0) {
                writeMsg(out, 14, build(sub -> {
                    if (run.statA > 0) sub.writeUInt32(11, run.statA);
                    if (run.statB > 0) sub.writeUInt32(12, run.statB);
                }));
            }
            if (run.pendingBuff != null && run.pendingBuff.candidates != null && !run.pendingBuff.candidates.isEmpty()) {
                writeMsg(out, 15, encodePendingBuff(run.pendingBuff));
            }
        });
    }

    private static byte[] encodeCurNode(Run run) {
        return build(out -> {
            if (run.activeMazeId > 0) out.writeUInt32(1, run.activeMazeId);
            if (run.mapId > 0) out.writeUInt32(5, run.mapId);
            if (run.groupId > 0) out.writeUInt32(7, run.groupId);
            if (run.activeNodeId > 0) out.writeUInt32(11, run.activeNodeId);
            if (run.pendingNodeSettle != null) writeMsg(out, 14, encodePendingNode(run.pendingNodeSettle));
        });
    }

    private static byte[] encodePendingNode(PendingNodeSettle p) {
        return build(out -> {
            if (p.oldResult != null) writeMsg(out, 4, encodeNodeResult(p.oldResult));
            if (p.newResult != null) writeMsg(out, 11, encodeNodeResult(p.newResult));
            if (p.nodeId > 0) out.writeUInt32(15, p.nodeId);
        });
    }

    private static byte[] encodePendingBuff(PendingBuff pb) {
        return build(out -> {
            if (pb.refreshLeft > 0) out.writeUInt32(9, pb.refreshLeft);
            if (pb.candidates != null) {
                for (var c : pb.candidates) if (c != null && c.id > 0) writeMsg(out, 13, encodeAvatarLineup(c));
            }
        });
    }

    private static byte[] encodeNodePlan(NodePlan plan) {
        return build(out -> {
            if (plan.lineup != null) {
                for (var a : plan.lineup) if (a != null && a.id > 0) writeMsg(out, 5, encodeAvatarLineup(a));
            }
            if (plan.nodeId > 0) out.writeUInt32(6, plan.nodeId);
        });
    }

    private static byte[] encodeNodeResult(NodeResult r) {
        return build(out -> {
            if (r.colorProgress > 0) out.writeUInt32(6, r.colorProgress);
            if (r.regularFinished) out.writeBool(7, true);
            if (r.colorFinished) out.writeBool(8, true);
            if (r.endStatus != 0) out.writeEnum(9, r.endStatus);
            if (r.lineup != null && !r.lineup.isEmpty()) writeMsg(out, 11, encodeLineupSnapshot(r.lineup));
            if (r.regularProgress > 0) out.writeUInt32(12, r.regularProgress);
            if (r.mvp != null && r.mvp.id > 0) writeMsg(out, 13, encodeAvatarLineup(r.mvp));
            if (r.nodeId > 0) out.writeUInt32(15, r.nodeId);
        });
    }

    private static byte[] encodeLineupSnapshot(List<AvatarSnapshot> members) {
        return build(out -> {
            for (var m : members) {
                if (m == null || m.avatarId <= 0) continue;
                writeMsg(out, 1, build(sub -> {
                    sub.writeUInt32(1, m.avatarId);
                    if (m.avatarType != 0) sub.writeUInt32(2, m.avatarType);
                    if (m.slot > 0) sub.writeUInt32(3, m.slot);
                    if (m.level > 0) sub.writeUInt32(4, m.level);
                    if (m.skinId > 0) sub.writeUInt32(5, m.skinId);
                    if (m.equipTid > 0) {
                        writeMsg(sub, 6, build(eq -> {
                            if (m.equipUniqueId > 0) eq.writeUInt32(1, m.equipUniqueId);
                            eq.writeUInt32(2, m.equipTid);
                            if (m.equipLevel > 0) eq.writeUInt32(3, m.equipLevel);
                            if (m.equipPromotion > 0) eq.writeUInt32(4, m.equipPromotion);
                            if (m.equipRank > 0) eq.writeUInt32(5, m.equipRank);
                        }));
                    }
                    if (m.relics != null && !m.relics.isEmpty()) {
                        writeMsg(sub, 7, build(relMap -> {
                            for (var rel : m.relics) {
                                if (rel == null || rel.tid <= 0) continue;
                                byte[] relVal = build(rv -> {
                                    if (rel.uniqueId > 0) rv.writeUInt32(1, rel.uniqueId);
                                    rv.writeUInt32(2, rel.tid);
                                    if (rel.level > 0) rv.writeUInt32(3, rel.level);
                                    if (rel.mainAffixId > 0) rv.writeUInt32(4, rel.mainAffixId);
                                    if (rel.subAffixes != null) {
                                        for (var af : rel.subAffixes) {
                                            if (af == null || af.affixId <= 0) continue;
                                            writeMsg(rv, 5, build(afOut -> {
                                                afOut.writeUInt32(1, af.affixId);
                                                if (af.cnt > 0) afOut.writeUInt32(2, af.cnt);
                                                if (af.step > 0) afOut.writeUInt32(3, af.step);
                                            }));
                                        }
                                    }
                                });
                                writeMsg(relMap, 1, build(entry -> {
                                    entry.writeUInt32(1, rel.slot);
                                    writeMsg(entry, 2, relVal);
                                }));
                            }
                        }));
                    }
                }));
            }
        });
    }

    private static byte[] encodeGroupHistory(GroupHistory h) {
        return build(out -> {
            if (h.colorStarCount > 0) out.writeUInt32(1, h.colorStarCount);
            writePackedUInt32(out, 5, h.takenRegularStars);
            if (h.permanentBadgeGot) out.writeBool(8, true);
            if (h.limitedBadgeGot) out.writeBool(9, true);
            if (h.hardRecords != null) {
                for (var hr : h.hardRecords) {
                    if (hr == null || hr.mapId <= 0) continue;
                    writeMsg(out, 10, encodeHardRecord(hr));
                }
            }
            writePackedUInt32(out, 11, h.takenColorStars);
            if (h.groupId > 0) out.writeUInt32(14, h.groupId);
            if (h.regularStarCount > 0) out.writeUInt32(15, h.regularStarCount);
        });
    }

    private static byte[] encodeHardRecord(HardRecord hr) {
        return build(out -> {
            if (hr.nodes != null) {
                for (var n : hr.nodes) {
                    if (n == null || n.nodeId <= 0) continue;
                    writeMsg(out, 6, build(sub -> {
                        if (n.lineup != null && !n.lineup.isEmpty()) writeMsg(sub, 1, encodeLineupSnapshot(n.lineup));
                        if (n.colorFinished) sub.writeBool(3, true);
                        if (n.regularProgress > 0) sub.writeUInt32(6, n.regularProgress);
                        if (n.colorProgress > 0) sub.writeUInt32(8, n.colorProgress);
                        if (n.regularFinished) sub.writeBool(10, true);
                        sub.writeUInt32(11, n.nodeId);
                    }));
                }
            }
            if (hr.challengeTimes > 0) out.writeUInt32(12, hr.challengeTimes);
            if (hr.mapId > 0) out.writeUInt32(13, hr.mapId);
        });
    }

    private static byte[] encodeLastSetup(LastSetup s) {
        return build(out -> {
            if (s.squad != null) {
                for (var a : s.squad) if (a != null && a.id > 0) writeMsg(out, 5, encodeAvatarLineup(a));
            }
            if (s.groupId > 0) out.writeUInt32(11, s.groupId);
            if (s.mapId > 0) out.writeUInt32(14, s.mapId);
        });
    }

    private static byte[] encodeGroupSummary(GroupHistory h) {
        return build(out -> {
            if (h.groupId > 0) out.writeUInt32(1, h.groupId);
            if (h.regularStarCount > 0) out.writeUInt32(2, h.regularStarCount);
            if (h.colorStarCount > 0) out.writeUInt32(3, h.colorStarCount);
            if (h.limitedBadgeGot) out.writeBool(4, true);
            if (h.permanentBadgeGot) out.writeBool(5, true);
        });
    }

    private static byte[] encodeAvatarLineup(AvatarRef a) {
        return build(out -> {
            if (a.assistUid > 0) out.writeUInt32(7, a.assistUid);
            if (a.avatarType != 0) out.writeEnum(11, a.avatarType);
            if (a.id > 0) out.writeUInt32(12, a.id);
        });
    }

    // --- Wire primitives ---

    @FunctionalInterface
    private interface Writer { void write(ProtoSink out) throws IOException; }

    private static byte[] build(Writer w) {
        var bos = new ByteArrayOutputStream();
        var sink = ProtoSink.newInstance(bos);
        try {
            w.write(sink);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to encode ChallengeHoriz proto", e);
        }
        return bos.toByteArray();
    }

    private static byte[] encodeRetcodeOnly(int field, int retcode) {
        return build(out -> { if (retcode != 0) out.writeUInt32(field, retcode); });
    }

    private static void writeMsg(ProtoSink out, int field, byte[] payload) throws IOException {
        if (payload == null) return;
        out.writeUInt32NoTag((field << 3) | 2);
        out.writeUInt32NoTag(payload.length);
        out.writeRawBytes(payload);
    }

    private static void writePackedUInt32(ProtoSink out, int field, Collection<Integer> values) throws IOException {
        if (values == null || values.isEmpty()) return;
        byte[] body = build(sub -> { for (int v : values) sub.writeUInt32NoTag(v); });
        writeMsg(out, field, body);
    }

    private static byte[] readBytes(ProtoSource in) throws IOException {
        var buf = RepeatedByte.newEmptyInstance();
        in.readBytes(buf);
        return buf.toArray();
    }
}
