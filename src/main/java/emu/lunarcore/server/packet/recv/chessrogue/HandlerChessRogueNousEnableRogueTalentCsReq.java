package emu.lunarcore.server.packet.recv.chessrogue;

import emu.lunarcore.game.rogue.chess.NativeChessRogue4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeChessRogue4752.CMD_NOUS_ENABLE_TALENT_CS_REQ)
public class HandlerChessRogueNousEnableRogueTalentCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int tid = NativeChessRogue4752.parseEnableTalentId(data);
        var mgr = session.getPlayer().getChessRogueManager();
        int ret = mgr.enableNousTalent(tid);
        session.send(NativeChessRogue4752.packet(
                NativeChessRogue4752.CMD_NOUS_ENABLE_TALENT_SC_RSP,
                NativeChessRogue4752.nousEnableTalentRsp(ret, mgr.getProgress())));
    }
}
