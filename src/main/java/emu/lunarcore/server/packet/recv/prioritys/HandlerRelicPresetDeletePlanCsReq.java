package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_RELIC_PRESET_DELETE_PLAN_CS_REQ)
public class HandlerRelicPresetDeletePlanCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int planId = NativePriorityS4752.parseUInt32Field(data, 2);
        boolean ok = session.getPlayer().getMiscSystemsManager().deleteRelicPresetPlan(planId);
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_RELIC_PRESET_DELETE_PLAN_SC_RSP,
                NativePriorityS4752.relicPresetDeletePlanRsp(ok ? 0 : 1, planId)));
    }
}
