package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournEnterLayerCsReq)
public final class HandlerRogueTournEnterLayerCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.RogueTournEnterLayerScRsp);
        packet.setData(session.getPlayer().getRogueTournManager().enterLayer());
        session.send(packet);
    }
}

