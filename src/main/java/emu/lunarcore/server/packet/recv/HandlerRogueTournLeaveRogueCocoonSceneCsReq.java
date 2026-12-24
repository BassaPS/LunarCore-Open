package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournLeaveRogueCocoonSceneCsReq)
public final class HandlerRogueTournLeaveRogueCocoonSceneCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.RogueTournLeaveRogueCocoonSceneScRsp);
        packet.setData(session.getPlayer().getRogueTournManager().leaveCocoonScene());
        session.send(packet);
    }
}
