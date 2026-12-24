package emu.lunarcore.game.mission;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Collection;
import java.util.Map;

import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.packet.BasePacket;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/**
 * Exact 4.7.52 wire codecs for Plot, First-Talk NPC, MainMission custom/track/consume,
 * QuestRecord, and Story Raid RPCs. Every field number verified against primary 4.7.52 protocol.pb.
 */
public final class NativeStory4752 {
    public static final int CMD_FINISH_PLOT_CS_REQ = 1108;
    public static final int CMD_FINISH_PLOT_SC_RSP = 1101;
    public static final int CMD_FINISH_FIRST_TALK_NPC_CS_REQ = 2146;
    public static final int CMD_FINISH_FIRST_TALK_NPC_SC_RSP = 2195;
    public static final int CMD_FINISH_FIRST_TALK_PERF_CS_REQ = 2135;
    public static final int CMD_FINISH_FIRST_TALK_PERF_SC_RSP = 2137;
    public static final int CMD_UPDATE_MAIN_MISSION_CUSTOM_VAL_CS_REQ = 1226;
    public static final int CMD_UPDATE_MAIN_MISSION_CUSTOM_VAL_SC_RSP = 1255;
    public static final int CMD_UPDATE_TRACK_MAIN_MISSION_CS_REQ = 1233;
    public static final int CMD_UPDATE_TRACK_MAIN_MISSION_SC_RSP = 1229;
    public static final int CMD_FINISH_CONSUME_ITEM_MISSION_CS_REQ = 1235;
    public static final int CMD_FINISH_CONSUME_ITEM_MISSION_SC_RSP = 1237;
    public static final int CMD_TELEPORT_TO_MISSION_RESET_CS_REQ = 1224;
    public static final int CMD_TELEPORT_TO_MISSION_RESET_SC_RSP = 1249;
    public static final int CMD_GET_QUEST_RECORD_CS_REQ = 946;
    public static final int CMD_GET_QUEST_RECORD_SC_RSP = 995;
    public static final int CMD_START_RAID_CS_REQ = 2218;
    public static final int CMD_START_RAID_SC_RSP = 2250;
    public static final int CMD_LEAVE_RAID_CS_REQ = 2209;
    public static final int CMD_LEAVE_RAID_SC_RSP = 2221;
    public static final int CMD_GET_RAID_INFO_CS_REQ = 2249;
    public static final int CMD_GET_RAID_INFO_SC_RSP = 2203;
    public static final int CMD_GET_ALL_SAVE_RAID_CS_REQ = 2236;
    public static final int CMD_GET_ALL_SAVE_RAID_SC_RSP = 2211;
    public static final int CMD_SET_CLIENT_RAID_TARGET_COUNT_CS_REQ = 2219;
    public static final int CMD_SET_CLIENT_RAID_TARGET_COUNT_SC_RSP = 2237;

    private NativeStory4752() {}

    @FunctionalInterface
    private interface Body { void write(ProtoSink out) throws IOException; }

    private static byte[] encode(Body body) {
        var baos = new ByteArrayOutputStream();
        try { body.write(ProtoSink.newInstance(baos)); }
        catch (IOException e) { throw new IllegalStateException("Failed to encode NativeStory4752", e); }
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

    public static int parseUInt32(byte[] data, int fieldNum) throws IOException {
        var in = ProtoSource.newInstance(data);
        int v = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (fieldNum << 3)) v = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return v;
    }

    public record CustomValueReq(int mainMissionId, int value, String customStr) {}

    public static CustomValueReq parseUpdateCustomValue(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int mid = 0, val = 0;
        String str = "";
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (11 << 3)) mid = in.readUInt32();
            else if (tag == (12 << 3)) val = in.readUInt32();
            else if (tag == ((15 << 3) | 2)) {
                var u = us.hebi.quickbuf.Utf8String.newEmptyInstance();
                in.readString(u);
                str = u.toString();
            } else if (!in.skipField(tag)) break;
        }
        return new CustomValueReq(mid, val, str);
    }

    public record TrackMissionReq(int trackId, int targetId) {}

    public static TrackMissionReq parseTrackMission(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int track = 0, target = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (1 << 3)) track = in.readUInt32();
            else if (tag == (3 << 3)) target = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new TrackMissionReq(track, target);
    }

    public record RaidReq(int raidId, int worldLevel) {}

    public static RaidReq parseStartRaid(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int raidId = 0, wl = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (2 << 3)) raidId = in.readUInt32();
            else if (tag == (9 << 3)) wl = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new RaidReq(raidId, wl);
    }

    public record RaidTargetReq(int targetId, int progress) {}

    public static RaidTargetReq parseRaidTarget(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int progress = 0, tid = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (4 << 3)) progress = in.readUInt32();
            else if (tag == (13 << 3)) tid = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new RaidTargetReq(tid, progress);
    }

    // ---- Encoders ----

    public static byte[] finishPlotRsp(int retcode, int plotId) {
        return encode(out -> {
            if (plotId > 0) out.writeUInt32(5, plotId);
            if (retcode != 0) out.writeUInt32(6, retcode);
        });
    }

    public static byte[] finishFirstTalkNpcRsp(int retcode, int npcId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(3, retcode);
            if (npcId > 0) out.writeUInt32(6, npcId);
        });
    }

    public static byte[] finishFirstTalkPerfRsp(int retcode, int perfId) {
        return encode(out -> {
            if (perfId > 0) out.writeUInt32(5, perfId);
            if (retcode != 0) out.writeUInt32(14, retcode);
        });
    }

    public static byte[] updateCustomValueRsp(int retcode, int mainMissionId, Map<String, Integer> vals) {
        return encode(out -> {
            child(out, 11, encode(m -> {
                if (vals != null) {
                    int idx = 0;
                    for (var e : vals.entrySet()) {
                        int i = idx++;
                        child(m, 8, encode(cv -> {
                            cv.writeUInt32(2, i);
                            cv.writeUInt32(10, e.getValue());
                            if (!e.getKey().isEmpty()) cv.writeString(12, e.getKey());
                        }));
                    }
                }
                if (mainMissionId > 0) m.writeUInt32(10, mainMissionId);
                m.writeEnum(15, 1);
            }));
            if (retcode != 0) out.writeUInt32(15, retcode);
        });
    }

    public static byte[] updateTrackMissionRsp(int retcode, int prevTrack, int newTrack) {
        return encode(out -> {
            if (newTrack > 0) out.writeUInt32(3, newTrack);
            if (retcode != 0) out.writeUInt32(6, retcode);
            if (prevTrack > 0) out.writeUInt32(14, prevTrack);
        });
    }

    public static byte[] finishConsumeItemMissionRsp(int retcode, int subMissionId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(6, retcode);
            if (subMissionId > 0) out.writeUInt32(15, subMissionId);
        });
    }

    public static byte[] teleportMissionResetRsp(int retcode, Player player) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            if (player.getPos() != null) {
                var motion = emu.lunarcore.proto.MotionInfoOuterClass.MotionInfo.newInstance()
                        .setPos(player.getPos().toProto())
                        .setRot(player.getRot().toProto());
                out.writeMessage(6, motion);
            }
        });
    }

    public static byte[] getQuestRecordRsp(int retcode) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(13, retcode);
        });
    }

    public static byte[] startRaidRsp(int retcode, int raidId, int worldLevel, Player player) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            child(out, 15, encode(r -> {
                if (player.getCurrentLineup() != null) r.writeMessage(1, player.getCurrentLineup().toProto());
                if (raidId > 0) r.writeUInt32(2, raidId);
                r.writeUInt32(11, worldLevel);
                if (player.getScene() != null) r.writeMessage(13, player.getScene().toProto());
            }));
        });
    }

    public static byte[] leaveRaidRsp(int retcode, int raidId, int worldLevel) {
        return encode(out -> {
            if (raidId > 0) out.writeUInt32(10, raidId);
            if (retcode != 0) out.writeUInt32(11, retcode);
            out.writeUInt32(15, worldLevel);
        });
    }

    public static byte[] getRaidInfoRsp(int retcode, Collection<Integer> finishedRaidIds) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(13, retcode);
        });
    }

    public static byte[] getAllSaveRaidRsp(int retcode) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(9, retcode);
        });
    }

    public static byte[] setClientRaidTargetCountRsp(int retcode, int targetId, int progress) {
        return encode(out -> {
            if (targetId > 0) out.writeUInt32(5, targetId);
            if (retcode != 0) out.writeUInt32(6, retcode);
            if (progress > 0) out.writeUInt32(7, progress);
        });
    }
}
