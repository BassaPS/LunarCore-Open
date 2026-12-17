package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_SELECT_SUB_STORY_CS_REQ)
public class HandlerSelectChessRogueSubStoryCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeChessRogue4752.parseSelectSubStory(data);
        int opt = session.getPlayer().getChessRogueManager().selectSubStory(req.subStoryId(), req.optionId());
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_SELECT_SUB_STORY_SC_RSP,
                NativeChessRogue4752.selectSubStoryRsp(0, opt)));
    }
}
