package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_CONFIRM_ROLL_CS_REQ)
public class HandlerChessRogueConfirmRollCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var run = session.getPlayer().getChessRogueManager().confirmRoll();
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_CONFIRM_ROLL_SC_RSP,
                NativeChessRogue4752.confirmRollRsp(run == null ? 1 : 0, run)));
    }
}
