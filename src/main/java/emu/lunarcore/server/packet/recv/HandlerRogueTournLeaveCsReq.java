package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournLeaveCsReq)
public final class HandlerRogueTournLeaveCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.RogueTournLeaveScRsp);
        packet.setData(session.getPlayer().getRogueTournManager().leave());
        session.send(packet);
    }
}

