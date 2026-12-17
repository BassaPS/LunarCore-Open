package emu.lunarcore.server.packet.recv.activity;

import emu.lunarcore.game.activity.NativeActivity4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeActivity4752.CMD_TAKE_MATERIAL_REWARD_CS_REQ)
public class HandlerTakeMaterialSubmitActivityRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int id = NativeActivity4752.parseSingleUInt32(data, 15);
        var rewards = session.getPlayer().getActivityManager().takeMaterialSubmitReward(id);
        session.send(NativeActivity4752.packet(
                NativeActivity4752.CMD_TAKE_MATERIAL_REWARD_SC_RSP,
                NativeActivity4752.takeMaterialRewardRsp(rewards == null ? 1 : 0, id, rewards)));
    }
}
