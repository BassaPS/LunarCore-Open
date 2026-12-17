package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_CHEAT_ROLL_CS_REQ)
public class HandlerChessRogueCheatRollCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeChessRogue4752.parseCheatRoll(data);
        var run = session.getPlayer().getChessRogueManager().cheatRoll(req.surfaceId());
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_CHEAT_ROLL_SC_RSP,
                NativeChessRogue4752.cheatRollRsp(run == null ? 1 : 0, run)));
    }
}
