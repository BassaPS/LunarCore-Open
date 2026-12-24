package emu.lunarcore.server.packet.recv.horiz;

import emu.lunarcore.game.challenge.horiz.ChallengeHorizOpcodes;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(ChallengeHorizOpcodes.SubmitPendingNodeCsReq)
public final class HandlerChallengeHorizSubmitPendingNodeCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        session.getPlayer().getChallengeHorizManager().handle(ChallengeHorizOpcodes.SubmitPendingNodeCsReq, data);
    }
}