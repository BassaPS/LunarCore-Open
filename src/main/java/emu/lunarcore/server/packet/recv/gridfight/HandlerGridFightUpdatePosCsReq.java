package emu.lunarcore.server.packet.recv.gridfight;

import emu.lunarcore.game.gridfight.GridFightOpcodes;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(GridFightOpcodes.GridFightUpdatePosCsReq)
public final class HandlerGridFightUpdatePosCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        session.getPlayer().getGridFightManager().handle(GridFightOpcodes.GridFightUpdatePosCsReq, data, session.getRequestPacketId());
    }
}
