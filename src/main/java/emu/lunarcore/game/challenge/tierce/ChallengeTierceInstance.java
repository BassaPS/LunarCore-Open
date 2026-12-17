package emu.lunarcore.game.challenge.tierce;

import emu.lunarcore.data.excel.MazePlaneExcel;
import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.battle.MazeBuff;
import emu.lunarcore.game.challenge.ChallengeType;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.player.PlayerGameInstance;
import emu.lunarcore.game.scene.Scene;
import emu.lunarcore.game.scene.SceneEntityLoader;
import emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus;
import emu.lunarcore.proto.BattleStatisticsOuterClass.BattleStatistics;

/** Stage-specific loader and battle policy; regular ChallengeInstance is unaffected. */
public final class ChallengeTierceInstance extends PlayerGameInstance {
    private final ChallengeTierceManager manager;
    private final ChallengeTierceGameData.Plan plan;
    private final ChallengeTierceProgress.Run run;
    public ChallengeTierceInstance(Player player, ChallengeTierceManager manager, ChallengeTierceGameData.Plan plan, ChallengeTierceProgress.Run run) {
        setPlayer(player); this.manager = manager; this.plan = plan; this.run = run;
    }
    public ChallengeTierceGameData.Plan plan() { return plan; }
    public ChallengeTierceProgress.Run run() { return run; }
    public ChallengeTierceGameData.Node node() { return plan.nodes().get(run.stageIndex); }
    public boolean owns(Scene scene) { return run.active && scene != null && scene.getPlaneId() == node().plane() && scene.getFloorId() == node().floor(); }
    @Override public SceneEntityLoader getSceneEntityLoader(MazePlaneExcel plane, int floor) {
        return run.active && plane.getPlaneID() == node().plane() && floor == node().floor() ? ChallengeTierceEntityLoader.INSTANCE : null;
    }
    @Override public boolean allowOrdinaryBattleDrops(Battle battle) { return !owns(getPlayer().getScene()); }
    @Override public boolean allowBattleDefeatTeleport(Battle battle) { return !owns(getPlayer().getScene()); }
    @Override public void onBattleStart(Battle battle) {
        synchronized (getPlayer()) {
            if (!owns(getPlayer().getScene()) || run.stageComplete || run.failed) return;
            if (plan.type() == ChallengeType.STORY) {
                battle.setRoundsLimit(plan.pre().getChallengeCountDown());
                battle.addBattleTarget(1, 10003, manager.totalScore(run));
                if (plan.pre().getStoryExcel() != null)
                    for (int id : plan.pre().getStoryExcel().getBattleTargetID()) battle.addBattleTarget(5, id, manager.totalScore(run));
            } else if (plan.type() == ChallengeType.BOSS) {
                battle.addBattleTarget(1, 90004, 0); battle.addBattleTarget(1, 90005, 0);
            } else battle.setRoundsLimit(Math.max(0, plan.row().countDown - manager.totalCycles(run)));
            if (plan.pre().getMazeBuffID() != 0) battle.addBuff(new MazeBuff(plan.pre().getMazeBuffID(), 1, -1, -1));
            int buff = run.stages.get(run.stageIndex).buffId;
            if (buff != 0) battle.addBuff(new MazeBuff(buff, 1, -1, -1));
        }
    }
    @Override public void onBattleFinish(Battle battle, BattleEndStatus result, BattleStatistics stats) { manager.onBattleFinish(this, battle, result, stats); }
    @Override public void onLeave() { manager.onInstanceLeave(run); }
}
