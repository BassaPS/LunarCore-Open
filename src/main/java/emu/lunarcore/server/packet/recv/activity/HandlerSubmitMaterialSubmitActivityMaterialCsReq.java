package emu.lunarcore.server.packet.recv.activity;

import emu.lunarcore.game.activity.NativeActivity4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeActivity4752.CMD_SUBMIT_MATERIAL_CS_REQ)
public class HandlerSubmitMaterialSubmitActivityMaterialCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int id = NativeActivity4752.parseSingleUInt32(data, 15);
        boolean ok = session.getPlayer().getActivityManager().submitMaterialActivity(id);
        boolean claimed = session.getPlayer().getActivityProgress().materialClaimedIds.contains(id);
        session.send(NativeActivity4752.packet(
                NativeActivity4752.CMD_SUBMIT_MATERIAL_SC_RSP,
                NativeActivity4752.submitMaterialRsp(ok ? 0 : 1, id, claimed)));
    }
}
