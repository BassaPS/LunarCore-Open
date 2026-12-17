package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_RELIC_PRESET_GET_PLAN_CS_REQ)
public class HandlerRelicPresetGetPlanCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int avatarId = NativePriorityS4752.parseUInt32Field(data, 7);
        var plans = session.getPlayer().getMiscSystemsManager().getRelicPresetPlans(avatarId);
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_RELIC_PRESET_GET_PLAN_SC_RSP,
                NativePriorityS4752.relicPresetGetPlanRsp(0, avatarId, plans)));
    }
}
