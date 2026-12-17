package emu.lunarcore.server.packet.recv.activity;

import emu.lunarcore.game.activity.NativeActivity4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeActivity4752.CMD_GET_MULTIPLE_DROP_INFO_CS_REQ)
public class HandlerGetMultipleDropInfoCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var list = session.getPlayer().getActivityManager().getMultipleDropStatuses();
        session.send(NativeActivity4752.packet(
                NativeActivity4752.CMD_GET_MULTIPLE_DROP_INFO_SC_RSP,
                NativeActivity4752.getMultipleDropInfoRsp(0, list)));
    }
}
