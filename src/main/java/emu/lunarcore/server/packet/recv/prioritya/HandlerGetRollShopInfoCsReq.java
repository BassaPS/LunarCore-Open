package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_GET_ROLL_SHOP_INFO_CS_REQ)
public class HandlerGetRollShopInfoCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int shopId = NativePriorityA4752.parseUInt32(data, 9);
        var info = session.getPlayer().getPriorityAManager().getRollShopInfo(shopId);
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_GET_ROLL_SHOP_INFO_SC_RSP,
                NativePriorityA4752.getRollShopInfoRsp(0, info)));
    }
}
