package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_GET_STORY_AEON_TALK_CS_REQ)
public class HandlerGetChessRogueStoryAeonTalkInfoCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int storyId = NativeChessRogue4752.parseAeonTalkStoryId(data);
        var p = session.getPlayer().getChessRogueProgress();
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_GET_STORY_AEON_TALK_SC_RSP,
                NativeChessRogue4752.getStoryAeonTalkRsp(0, storyId, p.getAeonTalkCounts())));
    }
}
