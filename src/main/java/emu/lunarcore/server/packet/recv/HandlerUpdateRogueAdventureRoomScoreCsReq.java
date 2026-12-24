package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.NativeRogueSystems4752;
import emu.lunarcore.game.rogue.RogueSystemsService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.UpdateRogueAdventureRoomScoreCsReq)
public final class HandlerUpdateRogueAdventureRoomScoreCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        int score = NativeRogueSystems4752.decodeUint32Field(data, 4); byte[] out = RogueSystemsService.updateAdventureScore(session.getPlayer(), score);
        var packet = new BasePacket(CmdId.UpdateRogueAdventureRoomScoreScRsp);
        packet.setData(out);
        session.send(packet);
    }
}
