package emu.lunarcore.server.packet.recv.activity;

import emu.lunarcore.game.activity.NativeActivity4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeActivity4752.CMD_ENTER_FIGHT_ACTIVITY_STAGE_CS_REQ)
public class HandlerEnterFightActivityStageCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeActivity4752.parseEnterFightStage(data);
        var player = session.getPlayer();
        var battle = player.getActivityManager().startEventStageBattle(
                req.groupId(), req.avatarIds(), req.buffIds(),
                () -> {
                    var p = player.getActivityProgress();
                    p.normalize();
                    int prev = p.fightClearedDifficulty.getOrDefault(req.groupId(), 0);
                    if (req.difficulty() > prev) {
                        p.fightClearedDifficulty.put(req.groupId(), req.difficulty());
                        player.save();
                    }
                });
        session.send(NativeActivity4752.packet(
                NativeActivity4752.CMD_ENTER_FIGHT_ACTIVITY_STAGE_SC_RSP,
                NativeActivity4752.enterFightActivityStageRsp(battle == null ? 1 : 0, req.groupId(), req.difficulty(), battle)));
    }
}
