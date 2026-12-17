package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_SKIP_TEACHING_CS_REQ)
public class HandlerChessRogueSkipTeachingLevelCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var rewards = session.getPlayer().getChessRogueManager().skipTeachingLevel();
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_SKIP_TEACHING_SC_RSP,
                NativeChessRogue4752.skipTeachingRsp(0, rewards)));
    }
}
