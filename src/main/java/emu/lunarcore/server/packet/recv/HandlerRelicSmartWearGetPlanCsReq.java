package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(CmdId.RelicSmartWearGetPlanCsReq)
public class HandlerRelicSmartWearGetPlanCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int avatarId = NativePriorityS4752.parseUInt32Field(data, 8);
        var plans = session.getPlayer().getMiscSystemsManager().getSmartWearPlans(avatarId);
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_RELIC_SMART_WEAR_GET_PLAN_SC_RSP,
                NativePriorityS4752.relicSmartWearGetPlanRsp(0, avatarId, plans)));
    }
}
