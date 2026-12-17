package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.challenge.ChallengeInstance;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.Retcode;
import emu.lunarcore.server.packet.send.PacketEnterChallengeNextPhaseScRsp;

@Opcodes(CmdId.EnterChallengeNextPhaseCsReq)
public final class HandlerEnterChallengeNextPhaseCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) {
        var player = session.getPlayer();
        var instance = player.getInstance(ChallengeInstance.class);
        boolean entered = instance != null && instance.enterNextBossPhase();
        session.send(new PacketEnterChallengeNextPhaseScRsp(entered ? player.getScene().toProto() : null,
                entered ? 0 : Retcode.CHALLENGE_NOT_DOING.getVal()));
    }
}
