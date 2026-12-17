package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournGetAllArchiveCsReq)
public final class HandlerRogueTournGetAllArchiveCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.RogueTournGetAllArchiveScRsp);
        packet.setData(session.getPlayer().getRogueTournManager().archives());
        session.send(packet);
    }
}

