package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_RELIC_SMART_WEAR_UPDATE_PLAN_CS_REQ)
public class HandlerRelicSmartWearUpdatePlanCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityS4752.parseSmartWearPlanWrapper(data, 6);
        var plan = session.getPlayer().getMiscSystemsManager()
                .updateSmartWearPlan(req.planId(), req.avatarId(), req.insideList(), req.outsideList());
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_RELIC_SMART_WEAR_UPDATE_PLAN_SC_RSP,
                NativePriorityS4752.relicSmartWearUpdatePlanRsp(plan == null ? 1 : 0, plan)));
    }
}
