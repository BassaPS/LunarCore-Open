package emu.lunarcore.server.packet.recv.activity;

import emu.lunarcore.game.activity.NativeActivity4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeActivity4752.CMD_GET_LOGIN_ACTIVITY_CS_REQ)
public class HandlerGetLoginActivityCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var list = session.getPlayer().getActivityManager().getLoginActivities();
        session.send(NativeActivity4752.packet(
                NativeActivity4752.CMD_GET_LOGIN_ACTIVITY_SC_RSP,
                NativeActivity4752.getLoginActivityRsp(0, list)));
    }
}
