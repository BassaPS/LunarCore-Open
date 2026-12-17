package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.NativeRogueSystems4752;
import emu.lunarcore.game.rogue.RogueSystemsService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(5681)
public final class HandlerRogueNpcDisappearCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(5643);
        packet.setData(NativeRogueSystems4752.encodeRetcodeOnly(3, 0));
        session.send(packet);
    }
}
