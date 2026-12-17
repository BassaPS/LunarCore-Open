package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.proto.PVEBattleResultCsReqOuterClass.PVEBattleResultCsReq;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.send.PacketPVEBattleResultScRsp;

@Opcodes(CmdId.PVEBattleResultCsReq)
public class HandlerPVEBattleResultCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = PVEBattleResultCsReq.parseFrom(data);
        if(!emu.lunarcore.game.rogue.RogueDialogueBattle.acceptsResult(session.getPlayer(),req.getBattleId(),req.getStageId(),req.getEndStatus())) {
            session.send(new PacketPVEBattleResultScRsp());return;
        }

        Battle battle = session.getServer().getBattleService().finishBattle(
                session.getPlayer(),
                req.getEndStatus(),
                req.getStt()
        );

        if (battle != null) {
            var report = session.getPlayer().getCombatAnalyticsManager().onBattleFinished(battle, req.getEndStatus(), data);
            session.send(new PacketPVEBattleResultScRsp(req, battle));
            emu.lunarcore.game.rogue.RogueDialogueService.afterSelect(session.getPlayer());
            if (req.getEndStatus() == emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus.BATTLE_END_WIN) {
                int apGain = (battle.getMappingInfoId() > 0 || battle.getCocoonWave() > 0) ? 200 : 100;
                session.getPlayer().getActivityManager().addDailyActivePointAndNotify(apGain);
            }
            if (report != null) {
                if (report.totalDamage > 0 && session.getPlayer().getCombatAnalyticsData().autoChatSummary) {
                    session.getPlayer().sendMessage(
                            emu.lunarcore.game.combat.CombatAnalyticsManager.formatCompactSummary(report));
                }
                session.getPlayer().getCombatAnalyticsManager().schedulePostBattleTabletSync(
                        report.totalDamage > 0 && session.getPlayer().getCombatAnalyticsData().tabletAutoOpen);
            }
        } else {
            session.send(new PacketPVEBattleResultScRsp());
        }
    }

}
