package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournRenameArchiveCsReq)
public final class HandlerRogueTournRenameArchiveCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var r = NativeRogueTourn4752.decodeSlotName(data, 15, 9); byte[] out = session.getPlayer().getRogueTournManager().renameArchive(r.slot(), r.name());
        var packet = new BasePacket(CmdId.RogueTournRenameArchiveScRsp);
        packet.setData(out);
        session.send(packet);
    }
}
