package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_GIVE_UP_CS_REQ)
public class HandlerChessRogueGiveUpCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var mgr = session.getPlayer().getChessRogueManager();
        var rewards = mgr.settleRun(true);
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_GIVE_UP_SC_RSP,
                NativeChessRogue4752.giveUpRsp(0, session.getPlayer(), mgr.getProgress(), rewards)));
    }
}
