package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_TAKE_CITY_SHOP_REWARD_CS_REQ)
public class HandlerTakeCityShopRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityS4752.parseTakeCityShopRewardReq(data);
        var res = session.getPlayer().getMiscSystemsManager()
                .takeCityShopReward(req.shopId(), req.level());
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_TAKE_CITY_SHOP_REWARD_SC_RSP,
                NativePriorityS4752.takeCityShopRewardRsp(res.retcode(), res.shopId(), res.level(), res.rewards())));
    }
}
