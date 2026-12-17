package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_TAKE_ASSIST_REWARD_CS_REQ)
public class HandlerTakeAssistRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) {
        var res = session.getPlayer().getPriorityAManager().takeAssistReward();
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_TAKE_ASSIST_REWARD_SC_RSP,
                NativePriorityA4752.takeAssistRewardRsp(res.retcode(), res.rewards())));
    }
}
