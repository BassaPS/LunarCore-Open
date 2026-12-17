package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.rogue.RogueDialogueBattle;
import emu.lunarcore.game.rogue.RogueInstance;
import emu.lunarcore.server.packet.NativeSceneStage4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.send.PacketSceneEnterStageScRsp;

@Opcodes(CmdId.SceneEnterStageCsReq)
public class HandlerSceneEnterStageCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeSceneStage4752.read(data);
        var player=session.getPlayer();
        synchronized(player) {
            Battle battle;
            if(player.getInstance() instanceof RogueInstance)battle=RogueDialogueBattle.start(player,req.eventId(),req.rebattleType());
            else battle=req.eventId()>0&&req.rebattleType()==0?player.getServer().getBattleService().startBattle(player,req.eventId(),player.getWorldLevel()):null;
            session.send(new PacketSceneEnterStageScRsp(battle));
        }
    }
}
