package emu.lunarcore.game.challenge.peak;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.player.PlayerGameInstance;
import emu.lunarcore.game.scene.entity.EntityMonster;
import emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus;
import emu.lunarcore.proto.BattleStatisticsOuterClass.BattleStatistics;
import emu.lunarcore.server.packet.send.PacketSyncLineupNotify;

public final class ChallengePeakInstance extends PlayerGameInstance {
    private final ChallengePeakManager manager;
    private final ChallengePeakProgress.Run run;

    public ChallengePeakInstance(Player player, ChallengePeakManager manager, ChallengePeakProgress.Run run) {
        this.setPlayer(player); this.manager = manager; this.run = run;
    }

    public ChallengePeakProgress.Run getRun() { return run; }

    public int[] stages() {
        var boss = ChallengePeakGameData.boss(run.levelId);
        return run.hard && boss != null ? boss.HardEventIDList : ChallengePeakGameData.level(run.levelId).EventIDList;
    }

    private int[] targets() {
        var boss = ChallengePeakGameData.boss(run.levelId);
        return run.hard && boss != null ? new int[] {boss.HardTarget} : ChallengePeakGameData.level(run.levelId).NormalTargetList;
    }

    @Override public void onBattleStart(Battle battle) {
        var level = ChallengePeakGameData.level(run.levelId); var boss = ChallengePeakGameData.boss(run.levelId);
        for (int id : run.hard && boss != null ? boss.HardTagList : level.TagList) battle.addBuff(id);
        if (run.buffId > 0) battle.addBuff(run.buffId);
        for (int id : targets()) {
            var target = ChallengePeakGameData.target(id);
            if (target == null) continue;
            battle.addBattleTarget(5, id, 0);
            var entries = battle.getBattleTargets().get(5).getBattleTargetList();
            entries.get(entries.length() - 1).setTotalProgress(target.TargetParam);
        }
    }

    @Override public void onBattleFinish(Battle battle, BattleEndStatus result, BattleStatistics stats) {
        if (!run.active || run.status != 1) return;
        if (result == BattleEndStatus.BATTLE_END_QUIT) {
            var lineup = getPlayer().getCurrentLineup(); lineup.setMp(run.savedMp);
            getPlayer().moveTo(run.startPos, run.startRot);
            getPlayer().sendPacket(new PacketSyncLineupNotify(lineup));
            return;
        }
        updateRounds(run, stats, targets());
        if (result != BattleEndStatus.BATTLE_END_WIN) {
            run.status = 3; manager.settle(run, false, List.of()); return;
        }
        for (var monster : battle.getNpcMonsters()) if (!run.defeatedMonsters.contains(monster.getInstId())) run.defeatedMonsters.add(monster.getInstId());
        run.savedMp = getPlayer().getCurrentLineup().getMp();
        if (!getPlayer().getScene().getEntities(EntityMonster.class).isEmpty()) { manager.saveRun(); return; }
        run.status = 2;
        var reported = reportedTargets(stats);
        List<Integer> completed = new ArrayList<>();
        for (int id : targets()) {
            var target = ChallengePeakGameData.target(id);
            if (target == null || !"LessEqual".equals(target.ParamType)) continue;
            Integer actual = reported.get(id);
            // The actual round count verifies turn objectives. Missing death/other objectives remain unreported.
            if (actual == null && run.roundsKnown && target.AbilityName != null && target.AbilityName.startsWith("BattleTarget_TurnLimit")) actual = run.rounds;
            if (actual != null && actual >= 0 && actual <= target.TargetParam) completed.add(id);
        }
        manager.settle(run, true, completed);
    }

    private static HashMap<Integer, Integer> reportedTargets(BattleStatistics stats) {
        var result = new HashMap<Integer, Integer>();
        for (var entry : stats.getBattleTargetInfo()) if (entry.getKey() == 5) {
            result.clear(); // Native map duplicate keys replace the whole previous value.
            for (var target : entry.getValue().getBattleTargetList()) result.put(target.getId(), target.getProgress());
        }
        return result;
    }

    static void updateRounds(ChallengePeakProgress.Run run, BattleStatistics stats, int[] targetIds) {
        Integer observed = stats.hasRoundCnt() && stats.getRoundCnt() >= 0 ? stats.getRoundCnt() : null;
        if (observed == null && !stats.hasRoundCnt()) {
            var reported = reportedTargets(stats);
            for (int id : targetIds) {
                var config = ChallengePeakGameData.target(id);
                Integer progress = reported.get(id);
                if (config == null || config.AbilityName == null || !config.AbilityName.startsWith("BattleTarget_TurnLimit") || progress == null) continue;
                if (progress < 0 || observed != null && !observed.equals(progress)) { observed = null; break; }
                observed = progress;
            }
        }
        if (observed == null) run.roundsKnown = false;
        else run.rounds = Math.addExact(run.rounds, observed);
        // Once an encounter is unknown, later encounters cannot make the aggregate known again.
    }

    @Override public void onLeave() { manager.leaveInstance(run); }
}
