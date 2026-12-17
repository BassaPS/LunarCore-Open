package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.challenge.ChallengeInstance;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeChallenge4752;

public final class PacketStartPartialChallengeScRsp extends BasePacket {
    public PacketStartPartialChallengeScRsp(Player player, ChallengeInstance instance, int retcode) {
        super(CmdId.StartPartialChallengeScRsp);
        setData(NativeChallenge4752.partialResponse(retcode == 0 ? player.getScene().toProto() : null,
                retcode == 0 ? player.getCurrentLineup().toProto() : null,
                retcode == 0 ? instance.toProto() : null, retcode));
    }
}
