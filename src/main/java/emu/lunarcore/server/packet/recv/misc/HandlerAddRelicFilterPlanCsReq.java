package emu.lunarcore.server.packet.recv.misc;

import emu.lunarcore.game.misc.NativeMisc4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeMisc4752.CMD_ADD_RELIC_FILTER_PLAN_CS_REQ)
public class HandlerAddRelicFilterPlanCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeMisc4752.parseAddPlan(data);
        var plan = session.getPlayer().getMiscSystemsManager().addRelicFilterPlan(
                req.name(), req.marked(), req.avatarId(), req.iconBytes(), req.settingsBytes());
        session.send(NativeMisc4752.packet(NativeMisc4752.CMD_ADD_RELIC_FILTER_PLAN_SC_RSP, NativeMisc4752.addRelicFilterPlanRsp(0, plan)));
    }
}
