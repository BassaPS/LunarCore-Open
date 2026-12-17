package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_ENTER_NEXT_LAYER_CS_REQ)
public class HandlerChessRogueEnterNextLayerCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var run = session.getPlayer().getChessRogueManager().enterNextLayer();
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_ENTER_NEXT_LAYER_SC_RSP,
                NativeChessRogue4752.enterNextLayerRsp(run == null ? 1 : 0, session.getPlayer(), run)));
    }
}
