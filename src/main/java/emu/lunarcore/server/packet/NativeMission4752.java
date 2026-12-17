package emu.lunarcore.server.packet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;

import emu.lunarcore.game.mission.MissionManager;
import emu.lunarcore.game.mission.MissionProgress;
import emu.lunarcore.proto.MissionStatusOuterClass.MissionStatus;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;
import us.hebi.quickbuf.RepeatedByte;
import us.hebi.quickbuf.Utf8String;

/** Native 4.7.52 Mission and StoryLine wire boundary verified against protocol.pb. */
public final class NativeMission4752 {
    private NativeMission4752() {}

    public record FinishTalkRequest(int subMissionId, String talkStr, List<byte[]> rawCustomValues) {}

    /** GetMissionDataScRsp: 7=retcode, 9=repeated Mission(5=progress,7=status,15=id), 11=packed finished_main, 13=track_mission_id, 15=repeated MainMission(10=id,15=status). */
    public static byte[] encodeMissionData(MissionManager manager) {
        var progress = manager.getProgress();
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            // Active / finished sub missions (field 9)
            var allSubs = new TreeSet<Integer>(progress.subMissionProgress.keySet());
            allSubs.addAll(progress.finishedSubMissionIds);
            for (int subId : allSubs) {
                boolean done = progress.finishedSubMissionIds.contains(subId);
                int prog = progress.subMissionProgress.getOrDefault(subId, done ? 1 : 0);
                int status = done ? MissionStatus.MISSION_FINISH_VALUE : MissionStatus.MISSION_DOING_VALUE;
                byte[] entry = encodeSubMission(subId, status, prog);
                writeLengthDelimited(out, 9, entry);
            }
            // Finished main mission IDs (field 11, packed)
            var finishedMains = new ArrayList<>(progress.finishedMainMissionIds);
            Collections.sort(finishedMains);
            writePackedUInt32(out, 11, finishedMains);

            if (progress.trackMissionId > 0) {
                out.writeUInt32(13, progress.trackMissionId);
            }

            // Main mission records (field 15)
            var allMains = new TreeSet<Integer>(progress.acceptedMainMissionIds);
            allMains.addAll(progress.finishedMainMissionIds);
            for (int mainId : allMains) {
                int status = progress.finishedMainMissionIds.contains(mainId)
                        ? MissionStatus.MISSION_FINISH_VALUE
                        : MissionStatus.MISSION_DOING_VALUE;
                byte[] entry = encodeMainMission(mainId, status);
                writeLengthDelimited(out, 15, entry);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native GetMissionDataScRsp", e);
        }
        return bytes.toByteArray();
    }

    /** AcceptMainMissionCsReq: 11=main_mission_id. */
    public static int decodeAcceptMainMissionCsReq(byte[] data) {
        if (data == null || data.length == 0) return 0;
        var source = ProtoSource.newInstance(data);
        int mainMissionId = 0;
        try {
            int tag;
            while ((tag = source.readTag()) != 0) {
                if (tag == (11 << 3)) {
                    mainMissionId = source.readUInt32();
                } else {
                    source.skipField(tag);
                }
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid AcceptMainMissionCsReq", e);
        }
        return mainMissionId;
    }

    /** AcceptMainMissionScRsp: 9=main_mission_id, 14=retcode. */
    public static byte[] encodeAcceptMainMissionScRsp(int mainMissionId, int retcode) {
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            if (mainMissionId > 0) out.writeUInt32(9, mainMissionId);
            if (retcode != 0) out.writeUInt32(14, retcode);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode AcceptMainMissionScRsp", e);
        }
        return bytes.toByteArray();
    }

    /** FinishTalkMissionCsReq: 2=repeated MissionCustomValue, 8=sub_mission_id, 14=talk_str. */
    public static FinishTalkRequest decodeFinishTalkMissionCsReq(byte[] data) {
        if (data == null || data.length == 0) return new FinishTalkRequest(0, "", List.of());
        var source = ProtoSource.newInstance(data);
        int subId = 0;
        String talkStr = "";
        var customValues = new ArrayList<byte[]>();
        try {
            int tag;
            while ((tag = source.readTag()) != 0) {
                switch (tag) {
                    case (2 << 3) | 2 -> {
                        var buf = RepeatedByte.newEmptyInstance();
                        source.readBytes(buf);
                        customValues.add(buf.toArray());
                    }
                    case (8 << 3) -> subId = source.readUInt32();
                    case (14 << 3) | 2 -> {
                        var s = Utf8String.newEmptyInstance();
                        source.readString(s);
                        talkStr = s.toString();
                    }
                    default -> source.skipField(tag);
                }
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid FinishTalkMissionCsReq", e);
        }
        return new FinishTalkRequest(subId, talkStr, customValues);
    }

    /** FinishTalkMissionScRsp: 5=talk_str, 8=repeated MissionCustomValue, 13=retcode, 14=sub_mission_id. */
    public static byte[] encodeFinishTalkMissionScRsp(FinishTalkRequest req, int retcode) {
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            if (req.talkStr() != null && !req.talkStr().isEmpty()) out.writeString(5, req.talkStr());
            for (byte[] raw : req.rawCustomValues()) {
                writeLengthDelimited(out, 8, raw);
            }
            if (retcode != 0) out.writeUInt32(13, retcode);
            if (req.subMissionId() > 0) out.writeUInt32(14, req.subMissionId());
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode FinishTalkMissionScRsp", e);
        }
        return bytes.toByteArray();
    }

    /** GetStoryLineInfoScRsp: 2=trial_avatar_id_list, 3=unfinished_story_line_id_list, 9=cur_story_line_id, 13=retcode. */
    public static byte[] encodeStoryLineInfoScRsp(MissionManager manager) {
        MissionProgress progress = manager.getProgress();
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            writePackedUInt32(out, 3, manager.getUnfinishedStoryLineIds());
            if (progress.curStoryLineId > 0) out.writeUInt32(9, progress.curStoryLineId);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode GetStoryLineInfoScRsp", e);
        }
        return bytes.toByteArray();
    }

    private static byte[] encodeSubMission(int id, int status, int progress) throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        if (progress > 0) out.writeUInt32(5, progress);
        if (status != 0) out.writeEnum(7, status);
        if (id > 0) out.writeUInt32(15, id);
        return bytes.toByteArray();
    }

    private static byte[] encodeMainMission(int id, int status) throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        if (id > 0) out.writeUInt32(10, id);
        if (status != 0) out.writeEnum(15, status);
        return bytes.toByteArray();
    }

    private static void writePackedUInt32(ProtoSink out, int field, List<Integer> values) throws IOException {
        if (values == null || values.isEmpty()) return;
        var body = new ByteArrayOutputStream();
        var sink = ProtoSink.newInstance(body);
        for (int v : values) sink.writeUInt32NoTag(v);
        writeLengthDelimited(out, field, body.toByteArray());
    }

    private static void writeLengthDelimited(ProtoSink out, int field, byte[] payload) throws IOException {
        out.writeUInt32NoTag((field << 3) | 2);
        out.writeUInt32NoTag(payload.length);
        out.writeRawBytes(payload);
    }
}
