package emu.lunarcore.server.packet.send;

import emu.lunarcore.proto.GetChallengeGroupStatisticsScRspOuterClass.GetChallengeGroupStatisticsScRsp;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.challenge.ChallengeType;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeChallenge4752;

public class PacketGetChallengeGroupStatisticsScRsp extends BasePacket {

    public PacketGetChallengeGroupStatisticsScRsp(int groupId) {
        super(CmdId.GetChallengeGroupStatisticsScRsp);

        var data = GetChallengeGroupStatisticsScRsp.newInstance()
                .setGroupId(groupId);

        // Group IDs do not encode the mode. Use the same loaded configuration that
        // selects the challenge domain, including the current beta's PF/AS aliases.
        ChallengeType type = ChallengeType.MEMORY;
        for (var excel : GameData.getChallengeExcelMap().values()) {
            if (excel.getGroupID() != groupId) continue;
            if (excel.getType() == ChallengeType.BOSS) {
                type = ChallengeType.BOSS;
                break;
            }
            if (excel.getType() == ChallengeType.STORY) type = ChallengeType.STORY;
        }
        this.setData(NativeChallenge4752.encode(data, type));
    }
}
