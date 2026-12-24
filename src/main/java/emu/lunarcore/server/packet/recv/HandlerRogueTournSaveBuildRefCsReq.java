package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournSaveBuildRefCsReq)
public final class HandlerRogueTournSaveBuildRefCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var r = NativeRogueTourn4752.decodeSaveBuildRef(data); byte[] out = session.getPlayer().getRogueTournManager().saveBuildRef(r);
        var packet = new BasePacket(CmdId.RogueTournSaveBuildRefScRsp);
        packet.setData(out);
        session.send(packet);
    }
}
