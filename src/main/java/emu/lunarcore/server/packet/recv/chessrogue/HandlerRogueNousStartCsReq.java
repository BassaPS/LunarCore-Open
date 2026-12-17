package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_NOUS_START_CS_REQ)
public class HandlerRogueNousStartCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeChessRogue4752.parseStart(data);
        var run = session.getPlayer().getChessRogueManager().startRun(req);
        int ret = run == null ? 1 : 0;
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_START_SC_RSP,
                NativeChessRogue4752.startRsp(ret, session.getPlayer(), run)));
    }
}
