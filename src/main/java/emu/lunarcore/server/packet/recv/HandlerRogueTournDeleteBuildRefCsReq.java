package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournDeleteBuildRefCsReq)
public final class HandlerRogueTournDeleteBuildRefCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var slots = NativeRogueTourn4752.decodeUint32List(data, 15); byte[] out = session.getPlayer().getRogueTournManager().deleteBuildRefs(slots);
        var packet = new BasePacket(CmdId.RogueTournDeleteBuildRefScRsp);
        packet.setData(out);
        session.send(packet);
    }
}
