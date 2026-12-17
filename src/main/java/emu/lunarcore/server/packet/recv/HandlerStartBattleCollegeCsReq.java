package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.battle.NativeBattle4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeBattle4752.CMD_START_BATTLE_COLLEGE_CS_REQ)
public class HandlerStartBattleCollegeCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int id = NativeBattle4752.parseStartBattleCollegeId(data);
        var battle = session.getServer().getBattleService().startBattleCollege(session.getPlayer(), id);
        int retcode = battle == null ? 1 : 0;
        session.send(NativeBattle4752.packet(
                NativeBattle4752.CMD_START_BATTLE_COLLEGE_SC_RSP,
                NativeBattle4752.startBattleCollegeRsp(retcode, id, battle)));
    }
}
