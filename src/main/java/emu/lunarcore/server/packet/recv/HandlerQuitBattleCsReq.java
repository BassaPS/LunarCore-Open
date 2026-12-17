package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.battle.NativeBattle4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeBattle4752.CMD_QUIT_BATTLE_CS_REQ)
public class HandlerQuitBattleCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeBattle4752.parseQuitBattle(data);
        session.getServer().getBattleService().quitBattle(session.getPlayer(), req.stt());
        session.send(NativeBattle4752.packet(
                NativeBattle4752.CMD_QUIT_BATTLE_SC_RSP,
                NativeBattle4752.quitBattleRsp(0)));
    }
}
