package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_TAKE_ROLL_SHOP_REWARD_CS_REQ)
public class HandlerTakeRollShopRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int shopId = NativePriorityA4752.parseUInt32(data, 10);
        var res = session.getPlayer().getPriorityAManager().takeRollShopReward(shopId);
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_TAKE_ROLL_SHOP_REWARD_SC_RSP,
                NativePriorityA4752.takeRollShopRewardRsp(res)));
    }
}
