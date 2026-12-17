package emu.lunarcore.server.packet.recv.activity;

import emu.lunarcore.game.activity.NativeActivity4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeActivity4752.CMD_ENTER_FANTASTIC_STORY_CS_REQ)
public class HandlerEnterActivityFantasticStoryCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeActivity4752.parseEnterFantasticStage(data);
        var player = session.getPlayer();
        var battle = player.getActivityManager().startEventStageBattle(
                req.battleId(), req.avatarIds(), req.buffIds(),
                () -> {
                    var p = player.getActivityProgress();
                    p.normalize();
                    p.fantasticBestScores.merge(req.battleId(), 50000, Math::max);
                    player.save();
                });
        session.send(NativeActivity4752.packet(
                NativeActivity4752.CMD_ENTER_FANTASTIC_STORY_SC_RSP,
                NativeActivity4752.enterFantasticStoryStageRsp(battle == null ? 1 : 0, req.klId(), req.battleId(), battle)));
    }
}
