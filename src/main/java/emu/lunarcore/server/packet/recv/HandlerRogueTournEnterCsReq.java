package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournEnterCsReq)
public final class HandlerRogueTournEnterCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.RogueTournEnterScRsp);
        packet.setData(session.getPlayer().getRogueTournManager().enter());
        session.send(packet);
    }
}

