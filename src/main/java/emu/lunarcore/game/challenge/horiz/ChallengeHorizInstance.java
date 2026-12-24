package emu.lunarcore.game.challenge.horiz;

import java.util.*;

import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.MazePlaneExcel;
import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.battle.MazeBuff;
import emu.lunarcore.game.challenge.horiz.ChallengeHorizGameData.*;
import emu.lunarcore.game.challenge.horiz.ChallengeHorizProgress.Run;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.player.PlayerGameInstance;
import emu.lunarcore.game.scene.Scene;
import emu.lunarcore.game.scene.SceneEntityLoader;
import emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus;
import emu.lunarcore.proto.BattleStatisticsOuterClass.BattleStatistics;

/** Active arena instance for a ChallengeHoriz node battle. */
public final class ChallengeHorizInstance extends PlayerGameInstance {
    private final ChallengeHorizManager manager;
    private final GroupRow group;
    private final MapRow map;
    private final MazeRow maze;
    private final Arena arena;
    private final Run run;

    public ChallengeHorizInstance(Player player, ChallengeHorizManager manager,
                                  GroupRow group, MapRow map, MazeRow maze, Arena arena, Run run) {
        setPlayer(player);
        this.manager = manager;
        this.group = group;
        this.map = map;
        this.maze = maze;
        this.arena = arena;
        this.run = run;
    }

    public GroupRow group() { return group; }
    public MapRow map() { return map; }
    public MazeRow maze() { return maze; }
    public Arena arena() { return arena; }
    public Run run() { return run; }

    public boolean owns(Scene scene) {
        return run.active && run.inNode && scene != null
                && scene.getPlaneId() == arena.planeId()
                && scene.getFloorId() == arena.floorId();
    }

    @Override
    public SceneEntityLoader getSceneEntityLoader(MazePlaneExcel plane, int floor) {
        return run.active && run.inNode && plane.getPlaneID() == arena.planeId() && floor == arena.floorId()
                ? ChallengeHorizEntityLoader.INSTANCE
                : null;
    }

    @Override
    public boolean allowOrdinaryBattleDrops(Battle battle) {
        return !owns(getPlayer().getScene());
    }

    @Override
    public boolean allowBattleDefeatTeleport(Battle battle) {
        return !owns(getPlayer().getScene());
    }

    @Override
    public void onBattleStart(Battle battle) {
        synchronized (getPlayer()) {
            if (!owns(getPlayer().getScene())) return;

            // Configure round limits and battle targets by ChallengeHoriz archetype
            switch (maze.battleType == null ? "" : maze.battleType) {
                case "DDGDJCKKHPH" -> { // Fiction (24000 / 40000)
                    battle.setRoundsLimit(4);
                    battle.addBattleTarget(1, 10003, 0);
                }
                case "FOPBKOIHEFI" -> { // Wave (3 / 5 waves)
                    battle.setRoundsLimit(3);
                }
                case "NKDECDGECFL" -> { // Turnlimit (<=3 / <=1 rounds)
                    battle.setRoundsLimit(3);
                }
                case "FGPNECDKGAA" -> { // Unlimited
                    battle.setRoundsLimit(0);
                }
                default -> battle.setRoundsLimit(0);
            }
            if (maze.regularTargetId > 0) battle.addBattleTarget(5, maze.regularTargetId, 0);
            if (maze.colorTargetId > 0) battle.addBattleTarget(5, maze.colorTargetId, 0);

            // Node-specific MazeBuffs
            addBuffs(battle, maze.buffIds);
            addBuffs(battle, maze.extraBuffIds);

            // Squad duty-count buffs (ChallengeHorizBuffData: DPS / Assist / Healer)
            var dutyCounts = new HashMap<String, Integer>();
            for (var ref : run.squad) {
                if (ref == null || ref.id <= 0) continue;
                String tag = ChallengeHorizGameData.avatarTag(ref.id);
                dutyCounts.merge(tag, 1, Integer::sum);
            }
            for (var entry : dutyCounts.entrySet()) {
                int buffId = ChallengeHorizGameData.dutyBuffId(entry.getKey(), entry.getValue());
                addSafeBuff(battle, buffId, -1);
            }

            // Enhanced-avatar duty buffs (ChallengeHorizEnhanceData)
            var enhanceCounts = new HashMap<String, Integer>();
            var enhancedIds = new HashSet<Integer>();
            for (var ref : run.buffedAvatars) {
                if (ref == null || ref.id <= 0) continue;
                enhancedIds.add(ref.id);
                String tag = ChallengeHorizGameData.avatarTag(ref.id);
                enhanceCounts.merge(tag, 1, Integer::sum);
            }
            for (var entry : enhanceCounts.entrySet()) {
                int buffId = ChallengeHorizGameData.enhanceBuffId(entry.getKey(), entry.getValue());
                addSafeBuff(battle, buffId, -1);
            }

            // Per-avatar PowerUp buff (ChallengeHoriz_PowerUp_BuffID = 3035999) for enhanced/opening avatars
            int powerUpId = ChallengeHorizGameData.consts().powerUpBuffId;
            if (powerUpId > 0 && GameData.getMazeBuffExcelMap().get(powerUpId, 1) != null) {
                var lineup = battle.getLineup();
                if (lineup != null) {
                    var avatars = lineup.getAvatars();
                    for (int i = 0; i < avatars.size(); i++) {
                        int avatarId = avatars.get(i);
                        boolean powered = enhancedIds.contains(avatarId)
                                || (group.openingAvatarMap != null && group.openingAvatarMap.containsKey(String.valueOf(avatarId)));
                        if (powered) {
                            MazeBuff b = battle.addBuff(powerUpId, i, 0xffffffff);
                            if (b != null) b.addTargetIndex(i);
                        }
                    }
                }
            }
        }
    }

    private static void addBuffs(Battle battle, int[] buffIds) {
        if (buffIds == null) return;
        for (int buffId : buffIds) addSafeBuff(battle, buffId, -1);
    }

    private static void addSafeBuff(Battle battle, int buffId, int ownerIndex) {
        if (buffId <= 0) return;
        if (GameData.getMazeBuffExcelMap().get(buffId, 1) == null) return;
        battle.addBuff(new MazeBuff(buffId, 1, ownerIndex, -1));
    }

    @Override
    public void onBattleFinish(Battle battle, BattleEndStatus result, BattleStatistics stats) {
        manager.onBattleFinish(this, battle, result, stats);
    }

    @Override
    public void onLeave() {
        manager.onInstanceLeave(run);
    }
}
