package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.challenge.ChallengeInstance;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.ExtraLineupTypeOuterClass.ExtraLineupType;
import emu.lunarcore.proto.LineupInfoOuterClass.LineupInfo;
import java.util.ArrayList;
import emu.lunarcore.proto.GetCurChallengeScRspOuterClass.GetCurChallengeScRsp;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeChallenge4752;

public class PacketGetCurChallengeScRsp extends BasePacket {

    public PacketGetCurChallengeScRsp(Player player) {
        super(CmdId.GetCurChallengeScRsp);

        var data = GetCurChallengeScRsp.newInstance();
        var lineups = new ArrayList<LineupInfo>(2);

        ChallengeInstance instance = player.getInstance(ChallengeInstance.class);
        if (instance != null) {
            data.setChallengeInfo(instance.toProto());
            lineups.add(player.getLineupManager().getExtraLineupByType(ExtraLineupType.LINEUP_CHALLENGE_VALUE).toProto());
            if (instance.getExcel().getStageNum() >= 2)
                lineups.add(player.getLineupManager().getExtraLineupByType(ExtraLineupType.LINEUP_CHALLENGE_2_VALUE).toProto());
        } else {
            data.setRetcode(0);
        }

        this.setData(NativeChallenge4752.encode(data, lineups));
    }
}
