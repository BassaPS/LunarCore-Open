package emu.lunarcore.server.packet.recv.activity;

import emu.lunarcore.game.activity.NativeActivity4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeActivity4752.CMD_GET_MATERIAL_SUBMIT_DATA_CS_REQ)
public class HandlerGetMaterialSubmitActivityDataCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var p = session.getPlayer().getActivityProgress();
        p.normalize();
        session.send(NativeActivity4752.packet(
                NativeActivity4752.CMD_GET_MATERIAL_SUBMIT_DATA_SC_RSP,
                NativeActivity4752.getMaterialSubmitDataRsp(0, p)));
    }
}
