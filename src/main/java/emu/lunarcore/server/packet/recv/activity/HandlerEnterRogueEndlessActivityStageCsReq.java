package emu.lunarcore.server.packet.recv.activity;

import java.util.List;

import emu.lunarcore.game.activity.NativeActivity4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeActivity4752.CMD_ENTER_ROGUE_ENDLESS_STAGE_CS_REQ)
public class HandlerEnterRogueEndlessActivityStageCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeActivity4752.parseEnterRogueEndlessStage(data);
        var player = session.getPlayer();
        var battle = player.getActivityManager().startEventStageBattle(
                req.stageId(), req.avatarIds(), List.of(),
                () -> {
                    var p = player.getActivityProgress();
                    p.normalize();
                    p.rogueEndlessPoints += 10000;
                    player.save();
                });
        session.send(NativeActivity4752.packet(
                NativeActivity4752.CMD_ENTER_ROGUE_ENDLESS_STAGE_SC_RSP,
                NativeActivity4752.enterRogueEndlessStageRsp(battle == null ? 1 : 0, battle)));
    }
}
