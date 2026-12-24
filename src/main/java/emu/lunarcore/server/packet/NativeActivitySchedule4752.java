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
import emu.lunarcore.game.gridfight.GridFightCatalog;
import emu.lunarcore.game.rogue.RogueGameData;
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
            // Current native season/module identity; the existing private-server availability policy also applies here.
            int gridModule = GridFightCatalog.get().moduleId;
            if (advertised.add(gridModule)) schedule(output, gridModule, panelFor(gridModule), 0, Integer.MAX_VALUE);
            // Mirror the primary Rogue timetable; native Classic checks may also resolve their separate client Excel cache.
            var rogueSeason = RogueGameData.season(System.currentTimeMillis() / 1000);
            if (rogueSeason != null && advertised.add(rogueSeason.ScheduleDataID)) {
                schedule(output, rogueSeason.ScheduleDataID, 0, rogueSeason.begin(), rogueSeason.end());
            }
            // Current 4.7.52 native DU query advertises main3/sub2. Resolve its real module from the primary table.
            var tourn = tournModuleMap.get(302);
            if (tourn == null || tourn.ActivityModuleID <= 0) throw new IllegalStateException("Missing DU main3/sub2 activity module");
            // Native ActivityData.IsInTimeLimitSchedule compares this field with ActivityConfig.ActivityID.
            // It is not the UI panel: current DU activity60024 uses handbook panel60018.
            var tournActivity = activityFor(tourn.ActivityModuleID);
            if (advertised.add(tourn.ActivityModuleID)) schedule(output, tourn.ActivityModuleID, tournActivity.getId(), 0, Integer.MAX_VALUE);

            // Permanent Conventional Memoir (常時略伝) major events:
            // Advertise ONLY ResidentModuleList (permanent modules), NEVER limited-time ActivityModuleIDList
            // (sending limited-time modules forces them into the main Events tab with countdowns & broken overlays).
            int[][] permanentMemoirs = {
                    {50002, 5000201, 5000202, 5000203, 5000204},
                    {50005, 5000501, 5000502, 5000503, 5000504, 5000505},
                    {50006, 5000601, 5000602, 5000603, 5000604, 5000605},
                    {50009, 5000902}
            };
            for (int[] memoir : permanentMemoirs) {
                int panelId = memoir[0];
                if (!GameData.getActivityPanelExcelMap().containsKey(panelId)) continue;
                for (int i = 1; i < memoir.length; i++) {
                    int modId = memoir[i];
                    if (advertised.add(modId)) {
                        schedule(output, modId, panelId, 0, Integer.MAX_VALUE);
                    }
                }
            }
            if (data.hasRetcode()) output.writeUInt32(15, data.getRetcode());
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
        // 4.8.51 GetActivityScheduleConfigScRsp (2604): list=13, retcode=15; GDPFJPANHJC: end=1, begin=5, panel=7, module=8
        var bytes = new ByteArrayOutputStream();
        var child = ProtoSink.newInstance(bytes);
        child.writeInt64(1, end);
        child.writeInt64(5, begin);
        child.writeUInt32(7, panel);
        child.writeUInt32(8, module);
        byte[] payload = bytes.toByteArray();
        output.writeUInt32NoTag((13 << 3) | 2);
        output.writeUInt32NoTag(payload.length);
        output.writeRawBytes(payload);
    }
}
