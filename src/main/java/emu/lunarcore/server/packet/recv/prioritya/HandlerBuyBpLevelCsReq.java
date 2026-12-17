package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_BUY_BP_LEVEL_CS_REQ)
public class HandlerBuyBpLevelCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int buyCount = NativePriorityA4752.parseUInt32(data, 12);
        var mgr = session.getPlayer().getPriorityAManager();
        int ret = mgr.buyBpLevel(buyCount);
        if (ret == 0) {
            session.send(NativePriorityA4752.packet(
                    NativePriorityA4752.CMD_BATTLE_PASS_INFO_NOTIFY,
                    NativePriorityA4752.battlePassInfoNotify(session.getPlayer())));
        }
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_BUY_BP_LEVEL_SC_RSP,
                NativePriorityA4752.buyBpLevelRsp(ret)));
    }
}
