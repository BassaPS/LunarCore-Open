package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.NativeRogueSystems4752;
import emu.lunarcore.game.rogue.RogueSystemsService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueShopBeginBattleCsReq)
public final class HandlerRogueShopBeginBattleCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.RogueShopBeginBattleScRsp);
        packet.setData(NativeRogueSystems4752.encodeRetcodeOnly(2, 0));
        session.send(packet);
    }
}
