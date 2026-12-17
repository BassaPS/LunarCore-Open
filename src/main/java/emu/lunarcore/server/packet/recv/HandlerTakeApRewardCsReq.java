package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeActivity4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.Retcode;

@Opcodes(CmdId.TakeApRewardCsReq)
public class HandlerTakeApRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int level = NativeActivity4752.decodeTakeApRewardCsReq(data);
        var result = session.getPlayer().getActivityManager().takeApReward(level);
        var packet = new BasePacket(CmdId.TakeApRewardScRsp);
        packet.setData(NativeActivity4752.encodeTakeApRewardScRsp(level, result.rewards(), result.success() ? 0 : Retcode.FAIL.getVal()));
        session.send(packet);
        if (result.success()) {
            var notify = new BasePacket(CmdId.DailyActiveInfoNotify);
            notify.setData(NativeActivity4752.encodeDailyActiveInfoNotify(session.getPlayer()));
            session.send(notify);
        }
    }
}
