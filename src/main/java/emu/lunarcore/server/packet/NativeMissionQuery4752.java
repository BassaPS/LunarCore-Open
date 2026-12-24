package emu.lunarcore.server.packet;

import java.io.IOException;

import emu.lunarcore.proto.GetMainMissionCustomValueScRspOuterClass.GetMainMissionCustomValueScRsp;
import emu.lunarcore.proto.GetMissionStatusScRspOuterClass.GetMissionStatusScRsp;
import emu.lunarcore.proto.MainMissionDataOuterClass.MainMissionData;
import emu.lunarcore.proto.MissionCustomValueDataOuterClass.MissionCustomValueData;
import emu.lunarcore.proto.MissionOuterClass.Mission;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.RepeatedInt;

/** Native 4.7.52 output boundary; the existing query DTOs and mission decisions stay intact. */
public final class NativeMissionQuery4752 {
    private NativeMissionQuery4752() {
    }

    public static byte[] encode(GetMissionStatusScRsp data) {
        if (data.getMainMissionMcvList().length() != 0) {
            throw new UnsupportedOperationException("4.7.52 mission MCV query output has no verified legacy child mapping");
        }
        int size = packedSize(3, data.getUnfinishedMainMissionIdList());
        size = Math.addExact(size, packedSize(15, data.getCurversionFinishedMainMissionIdList()));
        size = Math.addExact(size, packedSize(4, data.getDisabledMainMissionIdList()));
        size = Math.addExact(size, packedSize(10, data.getFinishedMainMissionIdList()));
        if (data.hasRetcode()) size = Math.addExact(size, ProtoSink.computeUInt32Size(11, data.getRetcode()));
        for (Mission mission : data.getSubMissionStatusList()) {
            size = Math.addExact(size, messageSize(5, missionSize(mission)));
        }
        byte[] bytes = new byte[size];
        ProtoSink output = ProtoSink.newInstance(bytes, 0, size);
        try {
            writePacked(output, 3, data.getUnfinishedMainMissionIdList());
            writePacked(output, 15, data.getCurversionFinishedMainMissionIdList());
            writePacked(output, 4, data.getDisabledMainMissionIdList());
            writePacked(output, 10, data.getFinishedMainMissionIdList());
            if (data.hasRetcode()) output.writeUInt32(11, data.getRetcode());
            for (Mission mission : data.getSubMissionStatusList()) {
                writeHeader(output, 5, missionSize(mission));
                if (mission.hasProgress()) output.writeUInt32(7, mission.getProgress());
                if (mission.hasStatus()) output.writeEnum(12, mission.getStatusValue());
                if (mission.hasId()) output.writeUInt32(15, mission.getId());
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native mission status query", e);
        }
        output.checkNoSpaceLeft();
        return bytes;
    }

    public static byte[] encode(GetMainMissionCustomValueScRsp data) {
        int size = 0;
        for (MainMissionData mission : data.getMainMissionList()) {
            size = Math.addExact(size, messageSize(10, mainMissionSize(mission)));
        }
        if (data.hasRetcode()) size = Math.addExact(size, ProtoSink.computeUInt32Size(14, data.getRetcode()));
        byte[] bytes = new byte[size];
        ProtoSink output = ProtoSink.newInstance(bytes, 0, size);
        try {
            for (MainMissionData mission : data.getMainMissionList()) {
                writeHeader(output, 10, mainMissionSize(mission));
                for (MissionCustomValueData value : mission.getCustomValueList()) {
                    writeHeader(output, 8, customValueSize(value));
                    if (value.hasIndex()) output.writeUInt32(2, value.getIndex());
                    if (value.hasCustomValue()) output.writeUInt32(10, value.getCustomValue());
                }
                if (mission.hasId()) output.writeUInt32(10, mission.getId());
                if (mission.hasStatus()) output.writeEnum(15, mission.getStatusValue());
            }
            if (data.hasRetcode()) output.writeUInt32(14, data.getRetcode());
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native main mission custom value query", e);
        }
        output.checkNoSpaceLeft();
        return bytes;
    }

    private static int missionSize(Mission mission) {
        int size = 0;
        if (mission.hasProgress()) size = Math.addExact(size, ProtoSink.computeUInt32Size(7, mission.getProgress()));
        if (mission.hasStatus()) size = Math.addExact(size, ProtoSink.computeEnumSize(12, mission.getStatusValue()));
        if (mission.hasId()) size = Math.addExact(size, ProtoSink.computeUInt32Size(15, mission.getId()));
        return size;
    }

    private static int mainMissionSize(MainMissionData mission) {
        int size = 0;
        for (MissionCustomValueData value : mission.getCustomValueList()) {
            size = Math.addExact(size, messageSize(8, customValueSize(value)));
        }
        if (mission.hasId()) size = Math.addExact(size, ProtoSink.computeUInt32Size(10, mission.getId()));
        if (mission.hasStatus()) size = Math.addExact(size, ProtoSink.computeEnumSize(15, mission.getStatusValue()));
        return size;
    }

    private static int customValueSize(MissionCustomValueData value) {
        int size = 0;
        if (value.hasIndex()) size = Math.addExact(size, ProtoSink.computeUInt32Size(2, value.getIndex()));
        if (value.hasCustomValue()) size = Math.addExact(size, ProtoSink.computeUInt32Size(10, value.getCustomValue()));
        return size;
    }

    private static int packedBodySize(RepeatedInt values) {
        int size = 0;
        for (int value : values) size = Math.addExact(size, ProtoSink.computeUInt32SizeNoTag(value));
        return size;
    }

    private static int packedSize(int field, RepeatedInt values) {
        return values.length() == 0 ? 0 : messageSize(field, packedBodySize(values));
    }

    private static void writePacked(ProtoSink output, int field, RepeatedInt values) throws IOException {
        if (values.length() == 0) return;
        writeHeader(output, field, packedBodySize(values));
        for (int value : values) output.writeUInt32NoTag(value);
    }

    private static int messageSize(int field, int size) {
        return Math.addExact(ProtoSink.computeTagSize(field), Math.addExact(ProtoSink.computeUInt32SizeNoTag(size), size));
    }

    private static void writeHeader(ProtoSink output, int field, int size) throws IOException {
        output.writeUInt32NoTag((field << 3) | 2);
        output.writeUInt32NoTag(size);
    }
}
