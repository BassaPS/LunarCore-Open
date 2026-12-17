package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_ENTER_CELL_CS_REQ)
public class HandlerChessRogueEnterCellCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeChessRogue4752.parseEnterCell(data);
        var run = session.getPlayer().getChessRogueManager().enterCell(req.cellId(), req.selectCellId());
        int ret = run == null ? 1 : 0;
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_ENTER_CELL_SC_RSP,
                NativeChessRogue4752.enterCellRsp(ret, session.getPlayer(), run)));
    }
}
