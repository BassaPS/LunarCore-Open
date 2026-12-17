package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(6029)
public final class HandlerRogueTournDeleteArchiveCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        int slot = NativeRogueTourn4752.decodeUint32(data, 9); byte[] out = session.getPlayer().getRogueTournManager().deleteArchive(slot);
        var packet = new BasePacket(6032);
        packet.setData(out);
        session.send(packet);
    }
}
