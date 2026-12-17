package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_ENTER_AEON_ROOM_CS_REQ)
public class HandlerEnterChessRogueAeonRoomCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_ENTER_AEON_ROOM_SC_RSP,
                NativeChessRogue4752.enterAeonRoomRsp(0, session.getPlayer())));
    }
}
