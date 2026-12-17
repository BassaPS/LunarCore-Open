package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_TAKE_CHALLENGE_RAID_REWARD_CS_REQ)
public class HandlerTakeChallengeRaidRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int rewardId = NativePriorityA4752.parseUInt32(data, 9);
        var res = session.getPlayer().getPriorityAManager().takeChallengeRaidReward(rewardId);
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_TAKE_CHALLENGE_RAID_REWARD_SC_RSP,
                NativePriorityA4752.takeChallengeRaidRewardRsp(res.retcode(), res.rewardId(), res.rewards())));
    }
}
