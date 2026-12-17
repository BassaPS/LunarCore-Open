package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_TRAIN_VISITOR_BEHAVIOR_FINISH_CS_REQ)
public class HandlerTrainVisitorBehaviorFinishCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int visitorId = NativePriorityA4752.parseUInt32(data, 11);
        var res = session.getPlayer().getPriorityAManager().finishTrainVisitorBehavior(visitorId);
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_TRAIN_VISITOR_BEHAVIOR_FINISH_SC_RSP,
                NativePriorityA4752.trainVisitorBehaviorFinishRsp(res.retcode(), res.visitorId(), res.rewards())));
    }
}
