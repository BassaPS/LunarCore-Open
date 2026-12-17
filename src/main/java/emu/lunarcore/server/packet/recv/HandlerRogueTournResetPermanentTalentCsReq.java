package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(6053)
public final class HandlerRogueTournResetPermanentTalentCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(6048);
        packet.setData(session.getPlayer().getRogueTournManager().resetPermanentTalents());
        session.send(packet);
    }
}
