package emu.lunarcore.server.packet.recv.horiz;

import emu.lunarcore.game.challenge.horiz.ChallengeHorizOpcodes;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(ChallengeHorizOpcodes.RollbackNodeCsReq)
public final class HandlerChallengeHorizRollbackNodeCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        session.getPlayer().getChallengeHorizManager().handle(ChallengeHorizOpcodes.RollbackNodeCsReq, data);
    }
}