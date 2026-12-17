package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournGetCurRogueCocoonInfoCsReq)
public final class HandlerRogueTournGetCurRogueCocoonInfoCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) {
        var response = new BasePacket(CmdId.RogueTournGetCurRogueCocoonInfoScRsp);
        response.setData(session.getPlayer().getRogueTournManager().getCurCocoonInfo());
        session.send(response);
    }
}
