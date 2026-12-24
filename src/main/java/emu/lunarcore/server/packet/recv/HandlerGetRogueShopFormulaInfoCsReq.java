package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.NativeRogueSystems4752;
import emu.lunarcore.game.rogue.RogueSystemsService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.GetRogueShopFormulaInfoCsReq)
public final class HandlerGetRogueShopFormulaInfoCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var q = NativeRogueSystems4752.decodeShopQuery(data, 13, 1); byte[] out = RogueSystemsService.getShopFormulaInfo(session.getPlayer(), q.refresh());
        var packet = new BasePacket(CmdId.GetRogueShopFormulaInfoScRsp);
        packet.setData(out);
        session.send(packet);
    }
}
