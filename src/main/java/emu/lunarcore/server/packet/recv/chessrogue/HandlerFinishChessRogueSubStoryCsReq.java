package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_FINISH_SUB_STORY_CS_REQ)
public class HandlerFinishChessRogueSubStoryCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int subId = NativeChessRogue4752.parseFinishSubStoryId(data);
        int res = session.getPlayer().getChessRogueManager().finishSubStory(subId);
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_FINISH_SUB_STORY_SC_RSP,
                NativeChessRogue4752.finishSubStoryRsp(0, res, subId)));
    }
}
