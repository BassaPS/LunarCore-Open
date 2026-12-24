package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.NativeRogueSystems4752;
import emu.lunarcore.game.rogue.RogueSystemsService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.SetRogueExhibitionCsReq)
public final class HandlerSetRogueExhibitionCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var ids = NativeRogueSystems4752.decodeRepeatedUint32(data, 4); byte[] out = RogueSystemsService.setExhibition(session.getPlayer(), ids);
        var packet = new BasePacket(CmdId.SetRogueExhibitionScRsp);
        packet.setData(out);
        session.send(packet);
    }
}
