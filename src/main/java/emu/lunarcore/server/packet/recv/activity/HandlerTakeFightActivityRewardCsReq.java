package emu.lunarcore.server.packet.recv.activity;

import emu.lunarcore.game.activity.NativeActivity4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeActivity4752.CMD_TAKE_FIGHT_ACTIVITY_REWARD_CS_REQ)
public class HandlerTakeFightActivityRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeActivity4752.parseTakeFightReward(data);
        var rewards = session.getPlayer().getActivityManager().takeFightActivityReward(req.groupId(), req.difficulty());
        session.send(NativeActivity4752.packet(
                NativeActivity4752.CMD_TAKE_FIGHT_ACTIVITY_REWARD_SC_RSP,
                NativeActivity4752.takeFightActivityRewardRsp(rewards == null ? 1 : 0, req.groupId(), req.difficulty(), rewards)));
    }
}
