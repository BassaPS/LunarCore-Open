package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.GetMissionStatusCsReqOuterClass.GetMissionStatusCsReq;
import emu.lunarcore.proto.GetMissionStatusScRspOuterClass.GetMissionStatusScRsp;
import emu.lunarcore.proto.MissionOuterClass.Mission;
import emu.lunarcore.proto.MissionStatusOuterClass.MissionStatus;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeMissionQuery4752;

public class PacketGetMissionStatusScRsp extends BasePacket {

    public PacketGetMissionStatusScRsp(GetMissionStatusCsReq req) {
        this(req, null);
    }

    public PacketGetMissionStatusScRsp(GetMissionStatusCsReq req, Player player) {
        super(CmdId.GetMissionStatusScRsp);

        var data = GetMissionStatusScRsp.newInstance();
        boolean storyMode = player != null && player.getMissionManager().isEnabled();

        if (!storyMode) {
            for (int missionId : req.getMainMissionIdList()) {
                data.addFinishedMainMissionIdList(missionId);
            }

            for (int missionId : req.getSubMissionIdList()) {
                var mission = Mission.newInstance()
                        .setId(missionId)
                        .setStatus(MissionStatus.MISSION_FINISH);

                data.addSubMissionStatusList(mission);
            }
        } else {
            var progress = player.getMissionManager().getProgress();
            for (int missionId : req.getMainMissionIdList()) {
                if (progress.finishedMainMissionIds.contains(missionId)) {
                    data.addFinishedMainMissionIdList(missionId);
                } else {
                    data.addUnfinishedMainMissionIdList(missionId);
                }
            }
            for (int missionId : req.getSubMissionIdList()) {
                boolean done = progress.finishedSubMissionIds.contains(missionId);
                var mission = Mission.newInstance()
                        .setId(missionId)
                        .setStatus(done ? MissionStatus.MISSION_FINISH
                                : progress.subMissionProgress.containsKey(missionId) ? MissionStatus.MISSION_DOING : MissionStatus.MISSION_NONE)
                        .setProgress(progress.subMissionProgress.getOrDefault(missionId, done ? 1 : 0));
                data.addSubMissionStatusList(mission);
            }
        }

        this.setData(NativeMissionQuery4752.encode(data));
    }
}
