package emu.lunarcore.server.packet.recv.activity;

import emu.lunarcore.game.activity.NativeActivity4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeActivity4752.CMD_GET_FIGHT_ACTIVITY_DATA_CS_REQ)
public class HandlerGetFightActivityDataCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var p = session.getPlayer().getActivityProgress();
        p.normalize();
        session.send(NativeActivity4752.packet(
                NativeActivity4752.CMD_GET_FIGHT_ACTIVITY_DATA_SC_RSP,
                NativeActivity4752.getFightActivityDataRsp(0, session.getPlayer().getWorldLevel(), p)));
    }
}
