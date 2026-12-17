package emu.lunarcore.server.packet.recv.misc;

import emu.lunarcore.game.misc.NativeMisc4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeMisc4752.CMD_MODIFY_RELIC_FILTER_PLAN_CS_REQ)
public class HandlerModifyRelicFilterPlanCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeMisc4752.parseModifyPlan(data);
        var plan = session.getPlayer().getMiscSystemsManager().modifyRelicFilterPlan(
                req.slotIndex(), req.name(), req.iconBytes(), req.settingsBytes());
        session.send(NativeMisc4752.packet(NativeMisc4752.CMD_MODIFY_RELIC_FILTER_PLAN_SC_RSP, NativeMisc4752.modifyRelicFilterPlanRsp(plan == null ? 1 : 0, plan)));
    }
}
