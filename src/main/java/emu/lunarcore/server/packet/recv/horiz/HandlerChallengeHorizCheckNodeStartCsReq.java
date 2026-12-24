package emu.lunarcore.server.packet.recv.horiz;

import emu.lunarcore.game.challenge.horiz.ChallengeHorizOpcodes;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(ChallengeHorizOpcodes.CheckNodeStartCsReq)
public final class HandlerChallengeHorizCheckNodeStartCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        session.getPlayer().getChallengeHorizManager().handle(ChallengeHorizOpcodes.CheckNodeStartCsReq, data);
    }
}