package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_ROLL_DICE_CS_REQ)
public class HandlerChessRogueRollDiceCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var run = session.getPlayer().getChessRogueManager().rollDice();
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_ROLL_DICE_SC_RSP,
                NativeChessRogue4752.rollDiceRsp(run == null ? 1 : 0, run)));
    }
}
