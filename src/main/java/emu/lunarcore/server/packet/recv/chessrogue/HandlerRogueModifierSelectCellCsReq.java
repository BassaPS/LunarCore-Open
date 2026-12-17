package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_ROGUE_MODIFIER_SELECT_CELL_CS_REQ)
public class HandlerRogueModifierSelectCellCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int cellId = NativeChessRogue4752.parseModifierCellId(data);
        var rewards = session.getPlayer().getChessRogueManager().modifierSelectCell(cellId);
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_ROGUE_MODIFIER_SELECT_CELL_SC_RSP,
                NativeChessRogue4752.modifierSelectCellRsp(0, rewards)));
    }
}
