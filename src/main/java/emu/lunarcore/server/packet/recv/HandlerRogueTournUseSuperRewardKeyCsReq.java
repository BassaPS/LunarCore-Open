package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(6049)
public final class HandlerRogueTournUseSuperRewardKeyCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var r = NativeRogueTourn4752.decodeSuperKey(data); byte[] out = session.getPlayer().getRogueTournManager().useSuperRewardKey(r);
        var packet = new BasePacket(6080);
        packet.setData(out);
        session.send(packet);
    }
}
