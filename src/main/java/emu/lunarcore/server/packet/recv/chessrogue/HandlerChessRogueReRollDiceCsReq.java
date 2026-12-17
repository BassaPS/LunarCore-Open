package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_REROLL_DICE_CS_REQ)
public class HandlerChessRogueReRollDiceCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var run = session.getPlayer().getChessRogueManager().rerollDice();
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_REROLL_DICE_SC_RSP,
                NativeChessRogue4752.rerollDiceRsp(run == null ? 1 : 0, run)));
    }
}
