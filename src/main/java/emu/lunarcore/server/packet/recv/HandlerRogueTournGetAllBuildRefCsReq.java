package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournGetAllBuildRefCsReq)
public final class HandlerRogueTournGetAllBuildRefCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) {
        var response = new BasePacket(CmdId.RogueTournGetAllBuildRefScRsp);
        response.setData(session.getPlayer().getRogueTournManager().allBuildRefs());
        session.send(response);
    }
}
