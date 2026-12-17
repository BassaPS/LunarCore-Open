package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.challenge.ChallengeInstance;
import emu.lunarcore.game.challenge.ChallengeType;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.ExtraLineupTypeOuterClass.ExtraLineupType;
import emu.lunarcore.proto.StartChallengeScRspOuterClass.StartChallengeScRsp;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Retcode;
import emu.lunarcore.server.packet.NativeChallenge4752;
import us.hebi.quickbuf.RepeatedInt;

public class PacketStartChallengeScRsp extends BasePacket {

    public PacketStartChallengeScRsp(Retcode retcode) {
        super(CmdId.StartChallengeScRsp);

        var data = StartChallengeScRsp.newInstance()
                .setRetcode(retcode.getVal());

        this.setData(NativeChallenge4752.encode(data));
    }

    public PacketStartChallengeScRsp(Player player, int challengeId, RepeatedInt lineup1, RepeatedInt lineup2) {
        super(CmdId.StartChallengeScRsp);

        var data = StartChallengeScRsp.newInstance();
        var challenge = player.getInstance(ChallengeInstance.class);

        if (challenge != null) {
            data.setScene(player.getScene().toProto());
            data.setChallengeInfo(challenge.toProto());

            // Add challenge lineups
            data.addLineupList(player.getLineupManager().getExtraLineupByType(ExtraLineupType.LINEUP_CHALLENGE_VALUE).toProto());

            if (challenge.getExcel().getStageNum() >= 2) {
                data.addLineupList(player.getLineupManager().getExtraLineupByType(ExtraLineupType.LINEUP_CHALLENGE_2_VALUE).toProto());
            }

            // Fix for challenge boss instances
            if (challenge.getType() == ChallengeType.BOSS) {
                var info = data.getMutableExtInfo().getMutableBossInfo();

                info.getMutableFirstNode();
                info.getMutableSecondNode();
                for (int id : lineup1) info.addFirstHalfLineup(id);
                for (int id : lineup2) info.addSecondHalfLineup(id);
                if (challenge.getBuffs() != null) {
                    if (challenge.getBuffs().size() > 0)
                        info.getMutableFirstNode().setBuffId(challenge.getBuffs().getInt(0));
                    if (challenge.getBuffs().size() > 1)
                        info.getMutableSecondNode().setBuffId(challenge.getBuffs().getInt(1));
                }
            }
        } else {
            data.setRetcode(1);
        }

        this.setData(NativeChallenge4752.encode(data));
    }
}
