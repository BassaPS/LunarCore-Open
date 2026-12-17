package emu.lunarcore.server.packet.recv.activity;

import emu.lunarcore.game.activity.NativeActivity4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeActivity4752.CMD_TAKE_ROGUE_ENDLESS_POINT_REWARD_CS_REQ)
public class HandlerTakeRogueEndlessActivityPointRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int level = NativeActivity4752.parseSingleUInt32(data, 1);
        var player = session.getPlayer();
        var rewards = player.getActivityManager().takeRogueEndlessPointReward(level);
        var p = player.getActivityProgress();
        session.send(NativeActivity4752.packet(
                NativeActivity4752.CMD_TAKE_ROGUE_ENDLESS_POINT_REWARD_SC_RSP,
                NativeActivity4752.takeRogueEndlessPointRewardRsp(rewards == null ? 1 : 0, level, p.rogueEndlessPoints, p.rogueEndlessClaimedLevels, rewards)));
    }
}
