package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.battle.NativeBattle4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeBattle4752.CMD_QUIT_BATTLE_CS_REQ)
public class HandlerQuitBattleCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeBattle4752.parseQuitBattle(data);
        var battle = session.getServer().getBattleService().quitBattle(session.getPlayer(), req.stt());
        session.send(NativeBattle4752.packet(
                NativeBattle4752.CMD_QUIT_BATTLE_SC_RSP,
                NativeBattle4752.quitBattleRsp(0)));
        if (battle != null) {
            var report = session.getPlayer().getCombatAnalyticsManager().onBattleFinished(
                    battle,
                    emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus.BATTLE_END_QUIT,
                    data,
                    true);
            if (report != null) {
                if (report.totalDamage > 0 && session.getPlayer().getCombatAnalyticsData().autoChatSummary) {
                    session.getPlayer().sendMessage(
                            emu.lunarcore.game.combat.CombatAnalyticsManager.formatCompactSummary(report));
                }
                session.getPlayer().getCombatAnalyticsManager().schedulePostBattleTabletSync(
                        report.totalDamage > 0 && session.getPlayer().getCombatAnalyticsData().tabletAutoOpen);
            }
        }
    }
}
