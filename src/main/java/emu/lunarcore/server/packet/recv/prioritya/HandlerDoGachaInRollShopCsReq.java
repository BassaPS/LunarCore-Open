package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_DO_GACHA_IN_ROLL_SHOP_CS_REQ)
public class HandlerDoGachaInRollShopCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityA4752.parseDoGachaInRollShopReq(data);
        var res = session.getPlayer().getPriorityAManager()
                .doGachaInRollShop(req.rollShopId(), req.gachaCount());
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_DO_GACHA_IN_ROLL_SHOP_SC_RSP,
                NativePriorityA4752.doGachaInRollShopRsp(res)));
    }
}
