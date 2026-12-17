package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(6019)
public final class HandlerRogueTournRenameArchiveCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var r = NativeRogueTourn4752.decodeSlotName(data, 15, 9); byte[] out = session.getPlayer().getRogueTournManager().renameArchive(r.slot(), r.name());
        var packet = new BasePacket(6011);
        packet.setData(out);
        session.send(packet);
    }
}
