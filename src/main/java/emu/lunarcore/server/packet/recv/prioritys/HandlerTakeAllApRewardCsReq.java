package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_TAKE_ALL_AP_REWARD_CS_REQ)
public class HandlerTakeAllApRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) {
        var res = session.getPlayer().getActivityManager().takeAllApRewards();
        int retcode = res.claimedLevels().isEmpty() ? 1 : 0;
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_TAKE_ALL_AP_REWARD_SC_RSP,
                NativePriorityS4752.takeAllApRewardRsp(retcode, res.claimedLevels(), res.rewards())));
    }
}
