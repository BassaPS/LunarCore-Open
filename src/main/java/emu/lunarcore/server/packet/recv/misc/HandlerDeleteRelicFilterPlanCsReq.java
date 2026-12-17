package emu.lunarcore.server.packet.recv.misc;

import emu.lunarcore.game.misc.NativeMisc4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeMisc4752.CMD_DELETE_RELIC_FILTER_PLAN_CS_REQ)
public class HandlerDeleteRelicFilterPlanCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeMisc4752.parseDeletePlan(data);
        session.getPlayer().getMiscSystemsManager().deleteRelicFilterPlans(req.all(), req.slots());
        session.send(NativeMisc4752.packet(NativeMisc4752.CMD_DELETE_RELIC_FILTER_PLAN_SC_RSP, NativeMisc4752.deleteRelicFilterPlanRsp(0, req.all(), req.slots())));
    }
}
