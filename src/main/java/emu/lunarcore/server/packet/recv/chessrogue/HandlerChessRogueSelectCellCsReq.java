package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_SELECT_CELL_CS_REQ)
public class HandlerChessRogueSelectCellCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int cellId = NativeChessRogue4752.parseSelectCellId(data);
        boolean ok = session.getPlayer().getChessRogueManager().selectCell(cellId);
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_SELECT_CELL_SC_RSP,
                NativeChessRogue4752.selectCellRsp(ok ? 0 : 1)));
    }
}
