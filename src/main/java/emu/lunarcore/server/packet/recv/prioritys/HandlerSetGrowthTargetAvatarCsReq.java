package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_SET_GROWTH_TARGET_AVATAR_CS_REQ)
public class HandlerSetGrowthTargetAvatarCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityS4752.parseSetGrowthTargetAvatarReq(data);
        var res = session.getPlayer().getMiscSystemsManager()
                .setGrowthTarget(req.avatarId(), req.targetType(), req.growthList());
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_SET_GROWTH_TARGET_AVATAR_SC_RSP,
                NativePriorityS4752.setGrowthTargetAvatarRsp(
                        res.retcode(), res.avatarId(), res.targetType(), res.targetList())));
    }
}
