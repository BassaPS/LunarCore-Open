package emu.lunarcore.server.packet.recv.misc;

import emu.lunarcore.game.misc.NativeMisc4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeMisc4752.CMD_MARK_RELIC_FILTER_PLAN_CS_REQ)
public class HandlerMarkRelicFilterPlanCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeMisc4752.parseMarkPlan(data);
        session.getPlayer().getMiscSystemsManager().markRelicFilterPlans(req.all(), req.marked(), req.slots());
        session.send(NativeMisc4752.packet(NativeMisc4752.CMD_MARK_RELIC_FILTER_PLAN_SC_RSP, NativeMisc4752.markRelicFilterPlanRsp(0, req.all(), req.marked(), req.slots())));
    }
}
