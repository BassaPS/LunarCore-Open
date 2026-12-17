package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.battle.NativeBattle4752;
import emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeBattle4752.CMD_GET_CUR_BATTLE_INFO_CS_REQ)
public class HandlerGetCurBattleInfoCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var player = session.getPlayer();
        var battle = player.getBattle();
        BattleEndStatus status = battle == null ? BattleEndStatus.BATTLE_END_NONE : (battle.getResult() != null ? battle.getResult() : BattleEndStatus.BATTLE_END_NONE);
        int stageId = battle != null && battle.getStage() != null ? battle.getStage().getId() : 0;
        session.send(NativeBattle4752.packet(
                NativeBattle4752.CMD_GET_CUR_BATTLE_INFO_SC_RSP,
                NativeBattle4752.getCurBattleInfoRsp(0, battle, status, stageId)));
    }
}
