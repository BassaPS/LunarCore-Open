package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_RELIC_PRESET_ADD_PLAN_CS_REQ)
public class HandlerRelicPresetAddPlanCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityS4752.parseRelicPresetAddReq(data);
        var plan = session.getPlayer().getMiscSystemsManager()
                .addRelicPresetPlan(req.avatarId(), req.name(), req.sourceType(), req.iconType(), req.relicUids());
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_RELIC_PRESET_ADD_PLAN_SC_RSP,
                NativePriorityS4752.relicPresetAddPlanRsp(plan == null ? 1 : 0, plan)));
    }
}
