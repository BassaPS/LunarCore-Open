package emu.lunarcore.server.packet.recv.activity;

import emu.lunarcore.game.activity.NativeActivity4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeActivity4752.CMD_GET_FEVER_TIME_DATA_CS_REQ)
public class HandlerGetFeverTimeActivityDataCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var p = session.getPlayer().getActivityProgress();
        p.normalize();
        session.send(NativeActivity4752.packet(
                NativeActivity4752.CMD_GET_FEVER_TIME_DATA_SC_RSP,
                NativeActivity4752.getFeverTimeDataRsp(0, p.feverBestScores)));
    }
}
