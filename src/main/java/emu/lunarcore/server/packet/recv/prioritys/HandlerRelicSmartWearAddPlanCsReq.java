package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_RELIC_SMART_WEAR_ADD_PLAN_CS_REQ)
public class HandlerRelicSmartWearAddPlanCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityS4752.parseSmartWearPlanWrapper(data, 15);
        var plan = session.getPlayer().getMiscSystemsManager()
                .addSmartWearPlan(req.avatarId(), req.insideList(), req.outsideList());
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_RELIC_SMART_WEAR_ADD_PLAN_SC_RSP,
                NativePriorityS4752.relicSmartWearAddPlanRsp(plan == null ? 1 : 0, plan)));
    }
}
