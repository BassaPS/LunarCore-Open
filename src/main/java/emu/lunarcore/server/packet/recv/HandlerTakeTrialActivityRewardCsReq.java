package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeActivity4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.Retcode;

@Opcodes(CmdId.TakeTrialActivityRewardCsReq)
public class HandlerTakeTrialActivityRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int stageId = NativeActivity4752.decodeTakeTrialActivityRewardCsReq(data);
        var result = session.getPlayer().getActivityManager().takeTrialReward(stageId);
        var packet = new BasePacket(CmdId.TakeTrialActivityRewardScRsp);
        packet.setData(NativeActivity4752.encodeTakeTrialActivityRewardScRsp(stageId, result.rewards(), result.success() ? 0 : Retcode.FAIL.getVal()));
        session.send(packet);
    }
}
