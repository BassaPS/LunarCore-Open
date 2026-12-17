package emu.lunarcore.server.packet.recv.misc;

import emu.lunarcore.game.misc.NativeMisc4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeMisc4752.CMD_FAVOUR_ARCHIVE_CS_REQ)
public class HandlerFavourArchiveCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeMisc4752.parseFavourArchive(data);
        boolean ok = session.getPlayer().getMiscSystemsManager().favourArchive(req.itemId(), req.fav());
        session.send(NativeMisc4752.packet(NativeMisc4752.CMD_FAVOUR_ARCHIVE_SC_RSP, NativeMisc4752.favourArchiveRsp(ok ? 0 : 1, req.itemId(), req.fav())));
    }
}
