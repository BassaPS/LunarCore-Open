package emu.lunarcore.server.packet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;

import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.ActivityConfigExcel;
import emu.lunarcore.data.resource.ExcelMap;
import emu.lunarcore.data.resource.GameResource;
import emu.lunarcore.data.resource.ResourceType;
import emu.lunarcore.game.challenge.peak.ChallengePeakGameData;
import emu.lunarcore.proto.GetActivityScheduleConfigScRspOuterClass.GetActivityScheduleConfigScRsp;
import us.hebi.quickbuf.ProtoSink;

/** Native schedule boundary only. Availability does not grant completion or rewards. */
public final class NativeActivitySchedule4752 {
    private static final ExcelMap<ActivityConfigExcel> activityConfigExcelMap = new ExcelMap<>();
    private static final ExcelMap<TournModule> tournModuleMap = new ExcelMap<>();

    private NativeActivitySchedule4752() {}

    public static byte[] encode(GetActivityScheduleConfigScRsp data, int peakGroupId) {
        var bytes = new ByteArrayOutputStream();
        var output = ProtoSink.newInstance(bytes);
        var advertised = new HashSet<Integer>();
        try {
            for (var activity : data.getActivityScheduleList()) {
                // Legacy API names: activity_id was the panel, module_id the advertised module.
                schedule(output, activity.getModuleId(), activity.getActivityId(),
                        activity.getBeginTime(), activity.getEndTime());
                advertised.add(activity.getModuleId());
            }
            if (peakGroupId != 0) {
                var group = ChallengePeakGameData.group(peakGroupId);
                if (group == null) throw new IllegalArgumentException("Unknown Peak group " + peakGroupId);
                int module = group.ActivityModule;
                int panel = panelFor(module);
                // Existing private-server policy: historical content remains available.
                schedule(output, module, panel, 0, Integer.MAX_VALUE);
                advertised.add(module);
            }
            if (data.hasRetcode()) output.writeUInt32(14, data.getRetcode());
        } catch (IOException failure) {
            throw new IllegalStateException("Could not encode native activity schedule", failure);
        }
        return bytes.toByteArray();
    }

    private static int panelFor(int module) {
        return activityFor(module).getActivityPanelID();
    }

    private static ActivityConfigExcel activityFor(int module) {
        if (module == 0 || activityConfigExcelMap.size() == 0)
            throw new IllegalStateException("Native activity links were not loaded");
        ActivityConfigExcel result = null;
        for (var activity : activityConfigExcelMap.values()) {
            var modules = activity.getActivityModuleIDList();
            if (modules == null || Arrays.stream(modules).noneMatch(id -> id == module)) continue;
            if (result != null && result.getId() != activity.getId())
                throw new IllegalStateException("Ambiguous native activity identity for module " + module);
            result = activity;
        }
        if (result == null || result.getActivityPanelID() == 0 || !GameData.getActivityPanelExcelMap().containsKey(result.getActivityPanelID()))
            throw new IllegalStateException("Missing native activity panel for module " + module);
        return result;
    }

    @ResourceType(name = {"RogueTournModule.json"}, gameDataClass = NativeActivitySchedule4752.class)
    public static final class TournModule extends GameResource {
        public int MainTournID, SubTournID, ActivityModuleID;
        @Override public int getId() { return Math.addExact(Math.multiplyExact(MainTournID, 100), SubTournID); }
    }

    private static void schedule(ProtoSink output, int module, int panel, long begin, long end)
            throws IOException {
        var bytes = new ByteArrayOutputStream();
        var child = ProtoSink.newInstance(bytes);
        child.writeUInt32(6, module);
        child.writeInt64(11, end);
        child.writeInt64(13, begin);
        child.writeUInt32(14, panel);
        byte[] payload = bytes.toByteArray();
        output.writeUInt32NoTag((15 << 3) | 2);
        output.writeUInt32NoTag(payload.length);
        output.writeRawBytes(payload);
    }
}
