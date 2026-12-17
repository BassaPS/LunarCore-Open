package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.battle.NativeBattle4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeBattle4752.CMD_GET_BATTLE_COLLEGE_DATA_CS_REQ)
public class HandlerGetBattleCollegeDataCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var progress = session.getPlayer().getBattleExtraProgress();
        session.send(NativeBattle4752.packet(
                NativeBattle4752.CMD_GET_BATTLE_COLLEGE_DATA_SC_RSP,
                NativeBattle4752.getBattleCollegeDataRsp(0, progress.getFinishedBattleCollegeIds(), progress.getBattleCollegeStamina())));
    }
}
