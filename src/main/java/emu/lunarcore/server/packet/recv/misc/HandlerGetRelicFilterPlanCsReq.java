package emu.lunarcore.server.packet.recv.misc;

import emu.lunarcore.game.misc.NativeMisc4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeMisc4752.CMD_GET_RELIC_FILTER_PLAN_CS_REQ)
public class HandlerGetRelicFilterPlanCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var plans = session.getPlayer().getMiscSystemsManager().getProgress().getRelicFilterPlans().values();
        session.send(NativeMisc4752.packet(NativeMisc4752.CMD_GET_RELIC_FILTER_PLAN_SC_RSP, NativeMisc4752.getRelicFilterPlanRsp(0, plans)));
    }
}
