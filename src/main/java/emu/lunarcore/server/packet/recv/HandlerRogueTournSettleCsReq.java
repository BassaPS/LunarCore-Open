package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournSettleCsReq)
public final class HandlerRogueTournSettleCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.RogueTournSettleScRsp);
        packet.setData(session.getPlayer().getRogueTournManager().settle(true));
        session.send(packet);
    }
}

