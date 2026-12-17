package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeActivity4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.Retcode;

@Opcodes(CmdId.TakeQuestRewardCsReq)
public class HandlerTakeQuestRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] request) throws Exception {
        var reqIds = NativeActivity4752.decodeTakeQuestRewardCsReq(request);
        var result = session.getPlayer().getActivityManager().takeQuestRewards(reqIds);
        int retcode = result.claimedIds().isEmpty() ? Retcode.FAIL.getVal() : 0;
        var packet = new BasePacket(CmdId.TakeQuestRewardScRsp);
        packet.setData(NativeActivity4752.encodeTakeQuestRewardScRsp(result.claimedIds(), reqIds, result.rewards(), retcode));
        session.send(packet);
    }
}
