package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.challenge.ChallengeInstance;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.Retcode;
import emu.lunarcore.server.packet.send.PacketRestartChallengePhaseScRsp;

@Opcodes(CmdId.RestartChallengePhaseCsReq)
public final class HandlerRestartChallengePhaseCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) {
        var player = session.getPlayer();
        var instance = player.getInstance(ChallengeInstance.class);
        boolean restarted = instance != null && instance.restartCurrentPhase();
        session.send(new PacketRestartChallengePhaseScRsp(restarted ? player.getScene().toProto() : null,
                restarted ? 0 : Retcode.CHALLENGE_NOT_DOING.getVal()));
    }
}
