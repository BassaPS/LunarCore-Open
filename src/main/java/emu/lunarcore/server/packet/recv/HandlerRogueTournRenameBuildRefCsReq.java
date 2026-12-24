package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RougeTournRenameBuildRefCsReq)
public final class HandlerRogueTournRenameBuildRefCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var r = NativeRogueTourn4752.decodeSlotName(data, 3, 9); byte[] out = session.getPlayer().getRogueTournManager().renameBuildRef(r.slot(), r.name());
        var packet = new BasePacket(CmdId.RogueTournRenameBuildRefScRsp);
        packet.setData(out);
        session.send(packet);
    }
}
