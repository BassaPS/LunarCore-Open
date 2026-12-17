package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(6078)
public final class HandlerRogueTournGetAllBuildRefCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) {
        var response = new BasePacket(6077);
        response.setData(session.getPlayer().getRogueTournManager().allBuildRefs());
        session.send(response);
    }
}
