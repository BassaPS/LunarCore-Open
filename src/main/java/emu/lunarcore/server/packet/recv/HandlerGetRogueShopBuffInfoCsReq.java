package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.NativeRogueSystems4752;
import emu.lunarcore.game.rogue.RogueSystemsService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.GetRogueShopBuffInfoCsReq)
public final class HandlerGetRogueShopBuffInfoCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var q = NativeRogueSystems4752.decodeShopQuery(data, 5, 13); byte[] out = RogueSystemsService.getShopBuffInfo(session.getPlayer(), q.refresh());
        var packet = new BasePacket(CmdId.GetRogueShopBuffInfoScRsp);
        packet.setData(out);
        session.send(packet);
    }
}
