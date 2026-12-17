package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_RESET_DICE_SURFACE_CS_REQ)
public class HandlerResetRogueDiceSurfaceCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeChessRogue4752.parseEditDice(data);
        var faces = session.getPlayer().getChessRogueManager().editNousDice(req.branchId(), req.surfaceIds());
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_NOUS_EDIT_DICE_SC_RSP,
                NativeChessRogue4752.nousEditDiceRsp(0, req.branchId(), faces)));
    }
}
