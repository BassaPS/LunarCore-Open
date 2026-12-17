package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_TAKE_OFFERING_REWARD_CS_REQ)
public class HandlerTakeOfferingRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityS4752.parseTakeOfferingRewardReq(data);
        var res = session.getPlayer().getMiscSystemsManager()
                .takeOfferingReward(req.offeringId(), req.levels());
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_TAKE_OFFERING_REWARD_SC_RSP,
                NativePriorityS4752.takeOfferingRewardRsp(res.retcode(), res.snapshot(), res.rewards())));
    }
}
