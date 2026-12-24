package emu.lunarcore.server.packet.recv;

import java.util.List;
import emu.lunarcore.game.rogue.NativeRogueDownload4752;
import emu.lunarcore.game.rogue.RogueRosterService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.PickRogueAvatarCsReq)
public final class HandlerPickRogueAvatarCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        byte[] body;
        try { body = RogueRosterService.download(session.getPlayer(), NativeRogueDownload4752.request(data)); }
        catch (java.io.IOException malformed) { body = NativeRogueDownload4752.response(1, List.of()); }
        var response = new BasePacket(CmdId.PickRogueAvatarScRsp); response.setData(body); session.send(response);
    }
}
