package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournTriggerRoomSelectCsReq)
public final class HandlerRogueTournTriggerRoomSelectCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.RogueTournTriggerRoomSelectScRsp);
        packet.setData(session.getPlayer().getRogueTournManager().triggerRoomSelect());
        session.send(packet);
    }
}

