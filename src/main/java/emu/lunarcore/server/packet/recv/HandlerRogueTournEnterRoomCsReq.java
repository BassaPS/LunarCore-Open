package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournEnterRoomCsReq)
public final class HandlerRogueTournEnterRoomCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.RogueTournEnterRoomScRsp);
        packet.setData(session.getPlayer().getRogueTournManager().enterRoom(NativeRogueTourn4752.roomIndex(data)));
        session.send(packet);
    }
}

