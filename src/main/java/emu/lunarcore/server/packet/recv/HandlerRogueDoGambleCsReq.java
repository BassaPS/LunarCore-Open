package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.NativeRogueSystems4752;
import emu.lunarcore.game.rogue.RogueSystemsService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueDoGambleCsReq)
public final class HandlerRogueDoGambleCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.RogueDoGambleScRsp);
        packet.setData(RogueSystemsService.doGamble(session.getPlayer()));
        session.send(packet);
    }
}
