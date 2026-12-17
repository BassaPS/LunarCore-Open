package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(6064)
public final class HandlerRogueTournEnablePermanentTalentCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        int id = NativeRogueTourn4752.decodeUint32(data, 9); byte[] out = session.getPlayer().getRogueTournManager().enablePermanentTalent(id);
        var packet = new BasePacket(6055);
        packet.setData(out);
        session.send(packet);
    }
}
