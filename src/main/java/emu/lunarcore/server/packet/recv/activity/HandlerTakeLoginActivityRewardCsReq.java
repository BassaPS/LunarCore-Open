package emu.lunarcore.server.packet.recv.activity;

import emu.lunarcore.game.activity.NativeActivity4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeActivity4752.CMD_TAKE_LOGIN_ACTIVITY_REWARD_CS_REQ)
public class HandlerTakeLoginActivityRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeActivity4752.parseTakeLoginReward(data);
        var res = session.getPlayer().getActivityManager().takeLoginActivityReward(req.id(), req.takeDay());
        session.send(NativeActivity4752.packet(
                NativeActivity4752.CMD_TAKE_LOGIN_ACTIVITY_REWARD_SC_RSP,
                NativeActivity4752.takeLoginActivityRewardRsp(res.retcode(), res.id(), res.takeDay(), res.rewards())));
    }
}
