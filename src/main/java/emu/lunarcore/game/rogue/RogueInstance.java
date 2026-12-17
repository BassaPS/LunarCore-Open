package emu.lunarcore.game.rogue;

import java.io.IOException;
import java.util.List;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.MazePlaneExcel;
import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.battle.MazeBuff;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.player.PlayerGameInstance;
import emu.lunarcore.game.scene.Scene;
import emu.lunarcore.game.scene.SceneEntityLoader;
import emu.lunarcore.game.scene.entity.EntityMonster;
import emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus;
import emu.lunarcore.proto.BattleStatisticsOuterClass.BattleStatistics;
import emu.lunarcore.proto.rogue4752.RogueProtocol4752.SyncRogueExploreWinScNotify;
import emu.lunarcore.server.packet.send.PacketScenePlaneEventScNotify;

public final class RogueInstance extends PlayerGameInstance {
    private final RogueManager manager;
    private final RogueProgress.Run run;
    public RogueInstance(Player player, RogueManager manager, RogueProgress.Run run) { setPlayer(player); this.manager = manager; this.run = run; }
    public RogueProgress.Run getRun() { return run; }
    public RogueManager getManager() { return manager; }
    public RogueGameData.Room roomData() { var room = run.currentRoom(); return room == null ? null : RogueGameData.room(room.roomId); }
    public boolean owns(int plane, int floor) {
        var row = roomData(); var entry = row == null ? null : GameData.getMapEntranceExcelMap().get(row.MapEntrance);
        return run.active && entry != null && entry.getPlaneID() == plane && entry.getFloorID() == floor;
    }
    @Override public SceneEntityLoader getSceneEntityLoader(MazePlaneExcel plane, int floor) { return owns(plane.getPlaneID(), floor) ? RogueEntityLoader.INSTANCE : null; }
    @Override public int getSceneGameMode(Scene scene) { return owns(scene.getPlaneId(), scene.getFloorId()) ? 5 : super.getSceneGameMode(scene); }
    @Override public boolean allowOrdinaryBattleDrops(Battle battle) { return !owns(getPlayer().getScene().getPlaneId(), getPlayer().getScene().getFloorId()); }
    @Override public boolean allowBattleDefeatTeleport(Battle battle) { return !owns(getPlayer().getScene().getPlaneId(), getPlayer().getScene().getFloorId()); }
    public int monsterLevel() { var site = RogueGameData.site(run.mapId, run.currentSiteId); return site == null || site.LevelList.length == 0 ? 0 : site.LevelList[0]; }
    @Override public void onBattleStart(Battle battle) {
        synchronized (getPlayer()) {
            if (run.status != 1 || !owns(getPlayer().getScene().getPlaneId(), getPlayer().getScene().getFloorId())) return;
            for (var buff : run.blessings) {
                battle.addBuff(new MazeBuff(buff.id, buff.level, -1, -1));
                var row = RogueGameData.buff(buff.id, buff.level);
                if (row != null && "BattleEventBuff".equals(row.BattleEventBuffType)) {
                    int event = RogueGameData.battleEvent(row.RogueBuffType);
                    if (event > 0 && !battle.getBattleEvents().contains(event)) battle.getBattleEvents().add(event);
                }
            }
            if (monsterLevel() > 0) battle.setCustomLevel(monsterLevel());
            var previous = battle.getOnSerialize();
            battle.setOnSerialize(info -> { if (previous != null) previous.accept(info); info.getMutableBattleRogueMagicInfo().getMutableOOPCPMANCBO().setRogueMode(1); });
        }
    }
    @Override public void onBattleFinish(Battle battle, BattleEndStatus result, BattleStatistics stats) {
        synchronized (getPlayer()) {
            if (!run.active || run.status != 1 || run.currentRoom() == null) return;
            var scene = getPlayer().getScene();
            if (scene == null || !owns(scene.getPlaneId(), scene.getFloorId())) return;
            if (RogueDialogueBattle.finish(getPlayer(),battle,result)) return;
            if (result != BattleEndStatus.BATTLE_END_WIN) {
                var actors = run.actors; int oldStatus = run.status, oldMp = run.savedMp, oldLeader = run.savedLeader;
                try { run.status = 4; manager.saveRun(); }
                catch (RuntimeException failure) { run.status = oldStatus; run.actors = actors; run.savedMp = oldMp; run.savedLeader = oldLeader; throw failure; }
                manager.notifyStatus(); return;
            }
            completeDefeats(battle.getNpcMonsters());
        }
    }
    @Override public void onAdventureMonstersDefeated(List<EntityMonster> monsters) {
        synchronized (getPlayer()) {
            if (!getPlayer().isInBattle()) completeDefeats(monsters);
        }
    }
    private void completeDefeats(java.util.Collection<EntityMonster> monsters) {
        var scene = getPlayer().getScene();
        if (!run.active || run.status != 1 || run.currentRoom() == null || scene == null || !owns(scene.getPlaneId(), scene.getFloorId())) return;
        var room = run.currentRoom(); var row = roomData();
        var newlyDefeated = new java.util.LinkedHashMap<Long, EntityMonster>();
        for (var monster : monsters) {
            if (monster == null || monster.getScene() != scene || monster.isAlive()
                    || room.monsters.stream().noneMatch(spawn -> spawn.groupId == monster.getGroupId() && spawn.instId == monster.getInstId())) continue;
            long identity = ((long)monster.getGroupId() << 32) | Integer.toUnsignedLong(monster.getInstId());
            if (!room.defeated.contains(identity)) newlyDefeated.putIfAbsent(identity, monster);
        }
        if (newlyDefeated.isEmpty()) return;
        var progress = getPlayer().getRogueProgress();
        var oldDefeated = new java.util.ArrayList<>(room.defeated);
        var oldDraft = run.draft; var oldPool = run.draftPool; var oldActors = run.actors; var oldCurios = run.curios;
        var oldFirstPassed = progress.firstPassedAreas;
        boolean oldClear = room.cleared, oldWin = run.win;
        int oldStatus = room.status, oldCoin = run.coin, oldQueue = run.actionSeq, oldCount = run.pendingDrafts;
        int oldRerolls = run.rerolls, oldLimit = run.rerollLimit, oldMp = run.savedMp, oldLeader = run.savedLeader;
        boolean terminal = false; int gained = 0;
        try {
            room.defeated.addAll(newlyDefeated.keySet());
            room.cleared = room.monsters.stream().allMatch(spawn -> room.defeated.contains(((long)spawn.groupId << 32) | Integer.toUnsignedLong(spawn.instId)));
            terminal = room.cleared && row != null && row.RogueRoomType == 7 && room.nextSites.isEmpty();
            if (terminal) {
                run.win = true; room.status = 4;
                progress.firstPassedAreas = oldFirstPassed == null ? new java.util.ArrayList<>() : new java.util.ArrayList<>(oldFirstPassed);
                if (run.rooms.stream().noneMatch(value -> value.skipped) && !progress.firstPassedAreas.contains(run.areaId)) progress.firstPassedAreas.add(run.areaId);
            } else {
                // Explicit M7H private policy: 20..40 fragments per newly defeated encounter, excluding bosses.
                // Defeat identities and the wallet are committed in the same player document.
                if (row != null && row.RogueRoomType != 7) {
                    gained = RogueBattleRewards.fragments(newlyDefeated.size());
                }
                List<RogueGameData.Buff> pool = List.of();
                if (row != null) for (var monster : newlyDefeated.values()) {
                    int content = row.GroupWithContent.get(monster.getGroupId());
                    if (content > 0 && !(pool = RogueGameData.pool(content + 8000)).isEmpty()) break;
                }
                if (pool.isEmpty()) pool = RogueGameData.pool(row != null && row.RogueRoomType == 6 ? 100003 : 100005);
                manager.createDraft(pool, newlyDefeated.size());
            }
            var outcome = RogueCurios.victory(run, gained);
            run.coin = outcome.coin(); run.curios = outcome.curios(); gained = run.coin - oldCoin;
            progress.abilityPoints = Math.addExact(progress.abilityPoints, terminal ? 120 : 25);
            progress.weeklyScore = Math.addExact(progress.weeklyScore, terminal ? 2000 : 350);
            manager.saveRun();
        } catch (RuntimeException failure) {
            room.defeated = oldDefeated; room.cleared = oldClear; room.status = oldStatus;
            run.coin = oldCoin; run.curios = oldCurios; run.win = oldWin; run.actionSeq = oldQueue; run.pendingDrafts = oldCount;
            run.rerolls = oldRerolls; run.rerollLimit = oldLimit; run.draft = oldDraft; run.draftPool = oldPool;
            run.actors = oldActors; run.savedMp = oldMp; run.savedLeader = oldLeader; progress.firstPassedAreas = oldFirstPassed;
            throw failure;
        }
        getPlayer().sendPacket(new PacketScenePlaneEventScNotify((emu.lunarcore.game.inventory.GameItem)null));
        RogueCurios.publish(getPlayer(), run, oldCurios);
        if (gained > 0) RogueBattleRewards.publish(getPlayer(), run, gained);
        if (terminal) {
            manager.notifyRoom(room);
            getPlayer().sendPacket(NativeRogue4752.packet(1802, SyncRogueExploreWinScNotify.newInstance().setILOFGCAFHAH(true)));
        } else manager.notifyPending();
        manager.refreshDoors();
        RogueImmersionService.refresh(getPlayer());
    }
    @Override public byte[] handleRogueCommonPending(byte[] request) throws IOException {
        return owns(getPlayer().getScene().getPlaneId(), getPlayer().getScene().getFloorId()) ? manager.handlePending(request) : null;
    }
    @Override public void onLeave() { manager.onInstanceLeave(run); }
}
