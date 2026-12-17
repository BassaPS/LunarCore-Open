package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournGetSettleInfoCsReq)
public final class HandlerRogueTournGetSettleInfoCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.RogueTournGetSettleInfoScRsp);
        packet.setData(session.getPlayer().getRogueTournManager().settle(false));
        session.send(packet);
    }
}

