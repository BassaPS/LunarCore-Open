package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeActivity4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.Retcode;

@Opcodes(CmdId.FinishQuestCsReq)
public class HandlerFinishQuestCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeActivity4752.decodeFinishQuestCsReq(data);
        boolean ok = session.getPlayer().getActivityManager().finishQuest(req.questId());
        var packet = new BasePacket(CmdId.FinishQuestScRsp);
        packet.setData(NativeActivity4752.encodeFinishQuestScRsp(ok ? 0 : Retcode.FAIL.getVal()));
        session.send(packet);
        if (ok) {
            var notify = new BasePacket(CmdId.DailyActiveInfoNotify);
            notify.setData(NativeActivity4752.encodeDailyActiveInfoNotify(session.getPlayer()));
            session.send(notify);
        }
    }

}
