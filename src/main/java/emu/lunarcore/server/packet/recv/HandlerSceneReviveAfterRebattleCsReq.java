package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.battle.NativeBattle4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeBattle4752.CMD_SCENE_REVIVE_AFTER_REBATTLE_CS_REQ)
public class HandlerSceneReviveAfterRebattleCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        NativeBattle4752.parseSceneReviveRebattleType(data);
        session.getServer().getBattleService().reviveAfterRebattle(session.getPlayer());
        session.send(NativeBattle4752.packet(
                NativeBattle4752.CMD_SCENE_REVIVE_AFTER_REBATTLE_SC_RSP,
                NativeBattle4752.sceneReviveAfterRebattleRsp(0)));
    }
}
