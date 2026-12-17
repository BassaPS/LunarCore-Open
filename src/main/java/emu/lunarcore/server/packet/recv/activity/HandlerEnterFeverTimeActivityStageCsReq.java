package emu.lunarcore.server.packet.recv.activity;

import java.util.ArrayList;
import java.util.List;

import emu.lunarcore.game.activity.ActivityEventGameData;
import emu.lunarcore.game.activity.NativeActivity4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeActivity4752.CMD_ENTER_FEVER_TIME_STAGE_CS_REQ)
public class HandlerEnterFeverTimeActivityStageCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeActivity4752.parseEnterFeverStage(data);
        var player = session.getPlayer();
        var cfg = ActivityEventGameData.get().feverTimeStages().get(req.id());
        int stageId = cfg != null && cfg.stageId() > 0 ? cfg.stageId() : req.id();
        List<Integer> buffs = new ArrayList<>();
        if (req.buff1() > 0) buffs.add(req.buff1());
        if (req.buff2() > 0) buffs.add(req.buff2());
        if (cfg != null) buffs.addAll(cfg.buffIds());
        var battle = player.getActivityManager().startEventStageBattle(
                stageId, req.avatarIds(), buffs,
                () -> {
                    var p = player.getActivityProgress();
                    p.normalize();
                    p.feverBestScores.merge(req.id(), 10000, Math::max);
                    player.save();
                });
        session.send(NativeActivity4752.packet(
                NativeActivity4752.CMD_ENTER_FEVER_TIME_STAGE_SC_RSP,
                NativeActivity4752.enterFeverTimeStageRsp(battle == null ? 1 : 0, req.id(), battle)));
    }
}
