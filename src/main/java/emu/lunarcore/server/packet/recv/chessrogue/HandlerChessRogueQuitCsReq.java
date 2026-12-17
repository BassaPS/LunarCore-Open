package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_QUIT_CS_REQ)
public class HandlerChessRogueQuitCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var mgr = session.getPlayer().getChessRogueManager();
        var rewards = mgr.settleRun(false);
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_QUIT_SC_RSP,
                NativeChessRogue4752.quitRsp(0, session.getPlayer(), mgr.getProgress(), rewards)));
    }
}
