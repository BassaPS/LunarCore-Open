package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

/** Current three-stage lifecycle; state and output are coordinated by the player-owned manager. */
@Opcodes(CmdId.GetChallengeTierceControllerCsReq)
public final class HandlerGetChallengeTierceControllerCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        session.getPlayer().getChallengeTierceManager().handle(CmdId.GetChallengeTierceControllerCsReq, data);
    }
}
