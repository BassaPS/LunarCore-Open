package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_ENTER_CS_REQ)
public class HandlerChessRogueEnterCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        NativeChessRogue4752.parseEnterAreaId(data);
        var run = session.getPlayer().getChessRogueProgress().getActiveRun();
        int ret = (run == null || !run.isActive()) ? 1 : 0;
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_ENTER_SC_RSP,
                NativeChessRogue4752.enterRsp(ret, session.getPlayer(), run)));
    }
}
