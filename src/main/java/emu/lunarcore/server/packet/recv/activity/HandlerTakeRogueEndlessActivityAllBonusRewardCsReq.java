package emu.lunarcore.server.packet.recv.activity;

import emu.lunarcore.game.activity.NativeActivity4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeActivity4752.CMD_TAKE_ROGUE_ENDLESS_ALL_BONUS_CS_REQ)
public class HandlerTakeRogueEndlessActivityAllBonusRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var player = session.getPlayer();
        var rewards = player.getActivityManager().takeRogueEndlessAllBonusRewards();
        var p = player.getActivityProgress();
        session.send(NativeActivity4752.packet(
                NativeActivity4752.CMD_TAKE_ROGUE_ENDLESS_ALL_BONUS_SC_RSP,
                NativeActivity4752.takeRogueEndlessAllBonusRsp(0, p.rogueEndlessPoints, p.rogueEndlessClaimedLevels, rewards)));
    }
}
