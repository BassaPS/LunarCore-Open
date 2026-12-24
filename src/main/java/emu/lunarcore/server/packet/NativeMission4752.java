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

    /** 4.8.51 GetMissionDataScRsp (1201): 3=track_mission_id, 6=repeated MainMission(2=status,8=id), 8=retcode, 14=repeated Mission(7=progress,12=status,15=id), 15=packed finished_main. */
    public static byte[] encodeMissionData(MissionManager manager) {
        var progress = manager.getProgress();
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            if (progress.trackMissionId > 0) {
                out.writeUInt32(3, progress.trackMissionId);
            }

            // Main mission records (4.8.51 field 6)
            var allMains = new TreeSet<Integer>(progress.acceptedMainMissionIds);
            allMains.addAll(progress.finishedMainMissionIds);
            for (int mainId : allMains) {
                int status = progress.finishedMainMissionIds.contains(mainId)
                        ? MissionStatus.MISSION_FINISH_VALUE
                        : MissionStatus.MISSION_DOING_VALUE;
                byte[] entry = encodeMainMission(mainId, status);
                writeLengthDelimited(out, 6, entry);
            }

            // Active / finished sub missions (4.8.51 field 14)
            var allSubs = new TreeSet<Integer>(progress.subMissionProgress.keySet());
            allSubs.addAll(progress.finishedSubMissionIds);
            for (int subId : allSubs) {
                boolean done = progress.finishedSubMissionIds.contains(subId);
                int prog = progress.subMissionProgress.getOrDefault(subId, done ? 1 : 0);
                int status = done ? MissionStatus.MISSION_FINISH_VALUE : MissionStatus.MISSION_DOING_VALUE;
                byte[] entry = encodeSubMission(subId, status, prog);
                writeLengthDelimited(out, 14, entry);
            }

            // Finished main mission IDs (4.8.51 field 15, packed)
            var finishedMains = new ArrayList<>(progress.finishedMainMissionIds);
            Collections.sort(finishedMains);
            writePackedUInt32(out, 15, finishedMains);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native GetMissionDataScRsp", e);
        }
        return bytes.toByteArray();
    }

    /** 4.8.51 AcceptMainMissionCsReq: 6=main_mission_id. */
    public static int decodeAcceptMainMissionCsReq(byte[] data) {
        if (data == null || data.length == 0) return 0;
        var source = ProtoSource.newInstance(data);
        int mainMissionId = 0;
        try {
            int tag;
            while ((tag = source.readTag()) != 0) {
                if (tag == (6 << 3)) {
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

    /** 4.8.51 AcceptMainMissionScRsp: 6=retcode, 15=main_mission_id. */
    public static byte[] encodeAcceptMainMissionScRsp(int mainMissionId, int retcode) {
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            if (retcode != 0) out.writeUInt32(6, retcode);
            if (mainMissionId > 0) out.writeUInt32(15, mainMissionId);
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

    /** 4.8.51 FinishTalkMissionScRsp: 2=repeated MissionCustomValue, 5=retcode, 13=talk_str, 15=sub_mission_id. */
    public static byte[] encodeFinishTalkMissionScRsp(FinishTalkRequest req, int retcode) {
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            for (byte[] raw : req.rawCustomValues()) {
                writeLengthDelimited(out, 2, raw);
            }
            if (retcode != 0) out.writeUInt32(5, retcode);
            if (req.talkStr() != null && !req.talkStr().isEmpty()) out.writeString(13, req.talkStr());
            if (req.subMissionId() > 0) out.writeUInt32(15, req.subMissionId());
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode FinishTalkMissionScRsp", e);
        }
        return bytes.toByteArray();
    }

    /** 4.8.51 GetStoryLineInfoScRsp: 3=unfinished_story_line_id_list, 7=trial_avatar_id_list, 9=retcode, 11=cur_story_line_id. */
    public static byte[] encodeStoryLineInfoScRsp(MissionManager manager) {
        MissionProgress progress = manager.getProgress();
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            writePackedUInt32(out, 3, manager.getUnfinishedStoryLineIds());
            if (progress.curStoryLineId > 0) out.writeUInt32(11, progress.curStoryLineId);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode GetStoryLineInfoScRsp", e);
        }
        return bytes.toByteArray();
    }

    private static byte[] encodeSubMission(int id, int status, int progress) throws IOException {
        // 4.8.51 Mission: 7=progress, 12=status, 15=id
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        if (progress > 0) out.writeUInt32(7, progress);
        if (status != 0) out.writeEnum(12, status);
        if (id > 0) out.writeUInt32(15, id);
        return bytes.toByteArray();
    }

    private static byte[] encodeMainMission(int id, int status) throws IOException {
        // 4.8.51 MainMission (KLFNCLPCJGO): 2=status, 8=id
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        if (status != 0) out.writeEnum(2, status);
        if (id > 0) out.writeUInt32(8, id);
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
