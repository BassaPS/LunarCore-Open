package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_NOUS_GET_TALENT_CS_REQ)
public class HandlerChessRogueNousGetRogueTalentInfoCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var p = session.getPlayer().getChessRogueProgress();
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_NOUS_GET_TALENT_SC_RSP,
                NativeChessRogue4752.nousGetTalentRsp(0, p)));
    }
}
