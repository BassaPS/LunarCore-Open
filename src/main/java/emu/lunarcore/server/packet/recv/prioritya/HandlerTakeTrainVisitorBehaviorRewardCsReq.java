package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_TAKE_TRAIN_VISITOR_BEHAVIOR_REWARD_CS_REQ)
public class HandlerTakeTrainVisitorBehaviorRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int visitorId = NativePriorityA4752.parseUInt32(data, 2);
        int ret = session.getPlayer().getPriorityAManager().takeTrainVisitorBehaviorReward(visitorId);
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_TAKE_TRAIN_VISITOR_BEHAVIOR_REWARD_SC_RSP,
                NativePriorityA4752.takeTrainVisitorBehaviorRewardRsp(ret, visitorId, ret == 0)));
    }
}
