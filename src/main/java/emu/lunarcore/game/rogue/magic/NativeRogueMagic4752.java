package emu.lunarcore.game.rogue.magic;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;

import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.ItemListOuterClass.ItemList;
import emu.lunarcore.server.packet.BasePacket;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/**
 * Exact 4.7.52 wire codecs for Simulated Universe: Unknowable Domain (RogueMagic 15 RPCs).
 * Every opcode and field number verified directly against primary 4.7.52 protocol.pb & commands.json.
 */
public final class NativeRogueMagic4752 {
    public static final int CMD_ROGUE_MAGIC_QUERY_CS_REQ = 7745;
    public static final int CMD_ROGUE_MAGIC_QUERY_SC_RSP = 7711;
    public static final int CMD_ROGUE_MAGIC_START_CS_REQ = 7708;
    public static final int CMD_ROGUE_MAGIC_START_SC_RSP = 7701;
    public static final int CMD_ROGUE_MAGIC_ENTER_CS_REQ = 7716;
    public static final int CMD_ROGUE_MAGIC_ENTER_SC_RSP = 7788;
    public static final int CMD_ROGUE_MAGIC_ENTER_LAYER_CS_REQ = 7712;
    public static final int CMD_ROGUE_MAGIC_ENTER_LAYER_SC_RSP = 7774;
    public static final int CMD_ROGUE_MAGIC_ENTER_ROOM_CS_REQ = 7703;
    public static final int CMD_ROGUE_MAGIC_ENTER_ROOM_SC_RSP = 7742;
    public static final int CMD_ROGUE_MAGIC_LEAVE_CS_REQ = 7760;
    public static final int CMD_ROGUE_MAGIC_LEAVE_SC_RSP = 7704;
    public static final int CMD_ROGUE_MAGIC_SETTLE_CS_REQ = 7746;
    public static final int CMD_ROGUE_MAGIC_SETTLE_SC_RSP = 7795;
    public static final int CMD_ROGUE_MAGIC_ENABLE_TALENT_CS_REQ = 7777;
    public static final int CMD_ROGUE_MAGIC_ENABLE_TALENT_SC_RSP = 7715;
    public static final int CMD_ROGUE_MAGIC_SCEPTER_DRESS_IN_UNIT_CS_REQ = 7706;
    public static final int CMD_ROGUE_MAGIC_SCEPTER_DRESS_IN_UNIT_SC_RSP = 7757;
    public static final int CMD_ROGUE_MAGIC_SCEPTER_TAKE_OFF_UNIT_CS_REQ = 7724;
    public static final int CMD_ROGUE_MAGIC_SCEPTER_TAKE_OFF_UNIT_SC_RSP = 7749;
    public static final int CMD_ROGUE_MAGIC_AUTO_DRESS_IN_UNIT_CS_REQ = 7755;
    public static final int CMD_ROGUE_MAGIC_AUTO_DRESS_IN_UNIT_SC_RSP = 7786;
    public static final int CMD_ROGUE_MAGIC_SET_AUTO_DRESS_CS_REQ = 7733;
    public static final int CMD_ROGUE_MAGIC_SET_AUTO_DRESS_SC_RSP = 7729;
    public static final int CMD_ROGUE_MAGIC_UNIT_COMPOSE_CS_REQ = 7725;
    public static final int CMD_ROGUE_MAGIC_UNIT_COMPOSE_SC_RSP = 7751;
    public static final int CMD_ROGUE_MAGIC_REVIVE_AVATAR_CS_REQ = 7783;
    public static final int CMD_ROGUE_MAGIC_REVIVE_AVATAR_SC_RSP = 7705;
    public static final int CMD_ROGUE_MAGIC_GET_MISC_REAL_TIME_DATA_CS_REQ = 7765;
    public static final int CMD_ROGUE_MAGIC_GET_MISC_REAL_TIME_DATA_SC_RSP = 7726;

    private NativeRogueMagic4752() {}

    @FunctionalInterface
    private interface Body { void write(ProtoSink out) throws IOException; }

    private static byte[] encode(Body body) {
        var baos = new ByteArrayOutputStream();
        try { body.write(ProtoSink.newInstance(baos)); }
        catch (IOException e) { throw new IllegalStateException("Failed to encode NativeRogueMagic4752", e); }
        return baos.toByteArray();
    }

    private static void child(ProtoSink out, int field, byte[] body) throws IOException {
        out.writeUInt32NoTag((field << 3) | 2);
        out.writeUInt32NoTag(body.length);
        out.writeRawBytes(body);
    }

    public static BasePacket packet(int cmdId, byte[] body) {
        return new BasePacket(cmdId) { { setData(body); } };
    }

    private static void readUIntList(ProtoSource in, int wt, List<Integer> out) throws IOException {
        if (wt == 0) out.add(in.readUInt32());
        else if (wt == 2) {
            int len = in.readLength();
            int lim = in.pushLimit(len);
            while (!in.isAtEnd()) out.add(in.readUInt32());
            in.popLimit(lim);
        }
    }

    private static ItemList toItemList(List<GameItem> items) {
        var list = ItemList.newInstance();
        if (items != null) for (var i : items) list.addItemList(i.toProto());
        return list;
    }

    // ==================== Parsers ====================

    public record StartReq(int areaId, int branchId, List<Integer> baseAvatars, List<Integer> trialAvatars) {}

    public static StartReq parseStartReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int areaId = 0, branchId = 0;
        List<Integer> base = new ArrayList<>(), trial = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 8) readUIntList(in, wt, trial);
            else if (f == 12) readUIntList(in, wt, base);
            else if (f == 14 && wt == 0) areaId = in.readUInt32();
            else if (f == 15 && wt == 0) branchId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new StartReq(areaId, branchId, base, trial);
    }

    public record EnterLayerReq(int curRoomId, int nextLayerId) {}

    public static EnterLayerReq parseEnterLayerReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int curRoom = 0, nextLayer = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (6 << 3)) curRoom = in.readUInt32();
            else if (tag == (13 << 3)) nextLayer = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new EnterLayerReq(curRoom, nextLayer);
    }

    public record EnterRoomReq(int curRoomId, int nextRoomId) {}

    public static EnterRoomReq parseEnterRoomReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int curRoom = 0, nextRoom = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (5 << 3)) curRoom = in.readUInt32();
            else if (tag == (10 << 3)) nextRoom = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new EnterRoomReq(curRoom, nextRoom);
    }

    public static int parseEnableTalentReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int talentId = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (9 << 3)) talentId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return talentId;
    }

    public record DressInUnitReq(int unitId, int scepterId, int slotId) {}

    public static DressInUnitReq parseDressInUnitReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int unitId = 0, scepterId = 0, slotId = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (2 << 3)) unitId = in.readUInt32();
            else if (tag == (4 << 3)) scepterId = in.readUInt32();
            else if (tag == (13 << 3)) slotId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new DressInUnitReq(unitId, scepterId, slotId);
    }

    public record TakeOffUnitReq(int scepterId, List<Integer> unitIds) {}

    public static TakeOffUnitReq parseTakeOffUnitReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int scepterId = 0;
        List<Integer> unitIds = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 8) readUIntList(in, wt, unitIds);
            else if (f == 13 && wt == 0) scepterId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new TakeOffUnitReq(scepterId, unitIds);
    }

    public static List<Integer> parseUIntListField(byte[] data, int field) throws IOException {
        var in = ProtoSource.newInstance(data);
        List<Integer> out = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == field) readUIntList(in, wt, out);
            else if (!in.skipField(tag)) break;
        }
        return out;
    }

    public static boolean parseSetAutoDressReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        boolean enabled = false;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (7 << 3)) enabled = in.readBool();
            else if (!in.skipField(tag)) break;
        }
        return enabled;
    }

    public static List<Integer> parseReviveAvatarIds(byte[] data) throws IOException {
        return parseUIntListField(data, 3);
    }

    // ==================== Core Sub-Message Encoders ====================

    /** OKCCLEEPELM: 7=scepterId, 9=level */
    private static byte[] encodeScepterBasic(int scepterId, int level) {
        return encode(out -> {
            if (scepterId > 0) out.writeUInt32(7, scepterId);
            if (level > 0) out.writeUInt32(9, level);
        });
    }

    /** OCBPJLLLJGO: 10=level, 11=unitId */
    private static byte[] encodeUnitBasic(int unitId, int level) {
        return encode(out -> {
            if (level > 0) out.writeUInt32(10, level);
            if (unitId > 0) out.writeUInt32(11, unitId);
        });
    }

    /** DFGAIOOGPPA: 14=FDBDLBAPDBE(9=rep OKPIPFKONMG(4=talentId, 14=status)), 15=talentPoints */
    private static byte[] encodeTalentInfo(RogueMagicProgress p, Player player) {
        int points = p.getTalentPoints();
        return encode(out -> {
            child(out, 14, encode(list -> {
                for (int tid : p.getEnabledTalentIds()) {
                    child(list, 9, encode(t -> {
                        t.writeUInt32(4, tid);
                        t.writeEnum(14, 2); // ENABLED
                    }));
                }
            }));
            if (points > 0) out.writeUInt32(15, points);
        });
    }

    /** CILKBJMGNGL (Meta/Query info): 4=clearedAreas, 9=rep NMOMMMGHMOA, 13=DFGAIOOGPPA (talents), 14=rep IFCNLKPPPHK (areas) */
    private static byte[] encodeMetaInfo(RogueMagicProgress p, Player player) {
        return encode(out -> {
            for (int cid : p.getClearedAreaIds()) out.writeUInt32(4, cid);
            for (int styleId = 1; styleId <= 4; styleId++) {
                int sid = styleId;
                child(out, 9, encode(st -> {
                    st.writeBool(3, true);
                    st.writeUInt32(11, sid);
                }));
            }
            child(out, 13, encodeTalentInfo(p, player));
            for (var area : RogueMagicGameData.get().areas().values()) {
                boolean cleared = p.getClearedAreaIds().contains(area.areaId()) || area.areaId() == 101;
                child(out, 14, encode(areaWrap -> {
                    for (int did : area.difficultyIds()) areaWrap.writeUInt32(2, did);
                    areaWrap.writeBool(3, true); // is_unlock
                    if (cleared) areaWrap.writeBool(7, true); // is_first_passed
                    areaWrap.writeUInt32(13, area.areaId()); // area_id (BHBJFFMACFD)
                }));
            }
        });
    }

    /** GCBCKOKEAJH (Current active run state) */
    private static byte[] encodeCurInfo(RogueMagicProgress p) {
        var run = p.getRun();
        if (run == null) return new byte[0];
        return encode(out -> {
            // 4: PLBAMNCLBHB (Scepter & MagicUnit state)
            child(out, 4, encode(scepterMgr -> {
                int idx = 0;
                for (var u : run.getBagUnits()) {
                    int bagIdx = ++idx;
                    child(scepterMgr, 2, encode(bagEntry -> {
                        bagEntry.writeUInt32(2, bagIdx);
                        child(bagEntry, 4, encodeScepterBasic(u.getUnitId(), u.getLevel()));
                    }));
                }
                for (var s : run.getScepters()) {
                    child(scepterMgr, 3, encode(sc -> {
                        child(sc, 6, encodeScepterBasic(s.getScepterId(), s.getLevel()));
                        for (var slotEntry : s.getSlotUnitIds().entrySet()) {
                            child(sc, 10, encode(slot -> {
                                slot.writeUInt32(6, slotEntry.getKey());
                                slot.writeUInt32(7, 1);
                                slot.writeUInt32(12, slotEntry.getValue());
                            }));
                        }
                        child(sc, 12, encodeUnitBasic(s.getScepterId(), s.getLevel()));
                    }));
                }
                if (run.getBranchId() > 0) scepterMgr.writeUInt32(5, run.getBranchId());
                if (p.isAutoDressInUnit()) scepterMgr.writeBool(14, true);
            }));
            // 6: JEIKFFFGONB (Lineup)
            child(out, 6, encode(lineup -> {
                for (int aid : run.getLineupAvatarIds()) {
                    child(lineup, 11, encode(av -> {
                        av.writeUInt32(5, aid);
                        av.writeEnum(8, 1); // NORMAL
                    }));
                }
                for (int tid : run.getTrialAvatarIds()) {
                    child(lineup, 11, encode(av -> {
                        av.writeUInt32(5, tid);
                        av.writeEnum(8, 2); // TRIAL
                    }));
                }
            }));
            // 14: KDHAIFIOKDN (Level / Layers / Rooms)
            child(out, 14, encode(lvl -> {
                if (run.getCurLayerId() > 0) lvl.writeUInt32(3, run.getCurLayerId());
                lvl.writeEnum(4, 1); // DOING
                for (int i = 0; i < run.getLayerIds().size(); i++) {
                    int layerId = run.getLayerIds().get(i);
                    int layerIdx = i;
                    child(lvl, 7, encode(l -> {
                        l.writeUInt32(2, layerIdx);
                        l.writeUInt32(5, layerId);
                        int roomId = layerId * 10 + 1;
                        child(l, 6, encode(rm -> {
                            rm.writeUInt32(4, roomId);
                            rm.writeEnum(6, run.getVisitedRoomIds().contains(roomId) ? 2 : 1);
                        }));
                        l.writeEnum(14, layerId == run.getCurLayerId() ? 1 : 0);
                        l.writeUInt32(15, roomId);
                    }));
                }
                if (run.getAreaId() > 0) lvl.writeUInt32(9, run.getAreaId());
                if (run.getCurRoomId() > 0) lvl.writeUInt32(15, run.getCurRoomId());
            }));
        });
    }

    /** EEILAINOLPO (Scene/Lineup wrapper): 9=SceneInfo, 15=LineupInfo */
    private static byte[] encodeSceneWrap(Player player) {
        return encode(out -> {
            if (player != null && player.getScene() != null) {
                var scene = player.getScene();
                child(out, 9, encode(s -> {
                    s.writeUInt32(1, scene.getWorldId());
                    s.writeUInt32(6, scene.getPlaneId());
                    s.writeUInt32(7, scene.getFloorId());
                    s.writeUInt32(8, scene.getEntryId());
                    s.writeUInt32(11, 1);
                }));
            }
            if (player != null && player.getCurrentLineup() != null) {
                var lineup = player.getCurrentLineup();
                child(out, 15, encode(l -> {
                    l.writeUInt32(2, 5);
                    l.writeUInt32(3, lineup.getIndex());
                    l.writeUInt32(10, lineup.getMp());
                }));
            }
        });
    }

    // ==================== Response Encoders (15 RPCs) ====================

    public static byte[] queryRsp(int retcode, RogueMagicProgress p, Player player) {
        return encode(out -> {
            child(out, 6, encodeMetaInfo(p, player));
            if (retcode != 0) out.writeUInt32(11, retcode);
            if (p.getRun() != null) child(out, 12, encodeCurInfo(p));
        });
    }

    public static byte[] startRsp(int retcode, RogueMagicProgress p, Player player) {
        return encode(out -> {
            if (retcode == 0) child(out, 9, encodeSceneWrap(player));
            if (retcode != 0) out.writeUInt32(10, retcode);
            if (p.getRun() != null) child(out, 13, encodeCurInfo(p));
        });
    }

    public static byte[] enterRsp(int retcode, RogueMagicProgress p, Player player) {
        return encode(out -> {
            if (p.getRun() != null) child(out, 3, encodeCurInfo(p));
            if (retcode != 0) out.writeUInt32(4, retcode);
            if (retcode == 0) child(out, 13, encodeSceneWrap(player));
        });
    }

    public static byte[] enterLayerRsp(int retcode, Player player) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(10, retcode);
            if (retcode == 0) child(out, 11, encodeSceneWrap(player));
        });
    }

    public static byte[] enterRoomRsp(int retcode, Player player) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(9, retcode);
            if (retcode == 0) child(out, 13, encodeSceneWrap(player));
        });
    }

    public static byte[] leaveRsp(int retcode, Player player) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(9, retcode);
            if (retcode == 0) child(out, 13, encodeSceneWrap(player));
        });
    }

    public static byte[] settleRsp(RogueMagicManager.SettleResult res, Player player) {
        return encode(out -> {
            if (res.retcode() == 0) {
                child(out, 5, encode(summary -> {
                    for (var s : res.finalScepters()) child(summary, 1, encodeScepterBasic(s.getScepterId(), s.getLevel()));
                    for (var u : res.finalUnits()) child(summary, 10, encodeUnitBasic(u.getUnitId(), u.getLevel()));
                }));
            }
            if (res.retcode() != 0) out.writeUInt32(9, res.retcode());
            if (res.rewards() != null && !res.rewards().isEmpty()) out.writeMessage(10, toItemList(res.rewards()));
            if (res.retcode() == 0) {
                child(out, 11, encodeSceneWrap(player));
                child(out, 15, encode(finish -> {
                    child(finish, 6, encode(n -> n.writeUInt32(11, res.clearedAreaId())));
                    child(finish, 14, encode(e -> e.writeUInt32(2, res.clearedAreaId())));
                }));
            }
        });
    }

    public static byte[] enableTalentRsp(int retcode, RogueMagicProgress p, Player player) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(7, retcode);
            child(out, 12, encodeTalentInfo(p, player));
        });
    }

    public static byte[] dressInUnitRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(1, retcode); });
    }

    public static byte[] takeOffUnitRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(5, retcode); });
    }

    public static byte[] autoDressInUnitRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(12, retcode); });
    }

    public static byte[] setAutoDressRsp(int retcode, boolean enabled) {
        return encode(out -> {
            if (enabled) out.writeBool(2, true);
            if (retcode != 0) out.writeUInt32(8, retcode);
        });
    }

    public static byte[] unitComposeRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(11, retcode); });
    }

    public static byte[] reviveAvatarRsp(int retcode) {
        return encode(out -> {
            if (retcode == 0) child(out, 2, new byte[0]);
            if (retcode != 0) out.writeUInt32(5, retcode);
        });
    }

    public static byte[] getMiscRealTimeDataRsp(int retcode, RogueMagicProgress p) {
        return encode(out -> {
            child(out, 3, encode(e -> {
                if (p.getTotalClearedRuns() > 0) e.writeUInt32(2, p.getTotalClearedRuns());
                if (p.getRun() != null) e.writeBool(4, true);
            }));
            child(out, 14, encode(n -> {
                if (p.getRun() != null) n.writeBool(10, true);
                if (p.getRun() != null) n.writeUInt32(11, p.getRun().getAreaId());
            }));
            if (retcode != 0) out.writeUInt32(15, retcode);
        });
    }
}
