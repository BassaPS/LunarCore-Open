package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(CmdId.ChessRogueQueryCsReq)
public class HandlerChessRogueQueryCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var progress = session.getPlayer().getChessRogueProgress();
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_QUERY_SC_RSP,
                NativeChessRogue4752.queryRsp(progress)));
    }
}
