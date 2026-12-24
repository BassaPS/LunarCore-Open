package emu.lunarcore.game.challenge.horiz;

import java.io.IOException;
import java.util.*;

import emu.lunarcore.LunarCore;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.RewardExcel;
import emu.lunarcore.game.avatar.GameAvatar;
import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.challenge.horiz.ChallengeHorizCodecs.*;
import emu.lunarcore.game.challenge.horiz.ChallengeHorizGameData.*;
import emu.lunarcore.game.challenge.horiz.ChallengeHorizProgress.*;
import emu.lunarcore.game.enums.ItemMainType;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.inventory.ItemParamMap;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.player.PlayerGameInstance;
import emu.lunarcore.game.player.lineup.PlayerLineup;
import emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus;
import emu.lunarcore.proto.BattleStatisticsOuterClass.BattleStatistics;
import emu.lunarcore.proto.ExtraLineupTypeOuterClass.ExtraLineupType;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.send.PacketSyncLineupNotify;

/** Full OSBETAWin4.8.51 ChallengeHoriz manager. Synchronized on owning Player. */
public final class ChallengeHorizManager {
    private static final int LINEUP_TYPE = ExtraLineupType.LINEUP_CHALLENGE_VALUE;
    private final Player player;
    private final ChallengeHorizProgress progress;
    private boolean transitioning;

    public ChallengeHorizManager(Player player) {
        this.player = player;
        this.progress = player.getChallengeHorizProgress();
        this.progress.normalize();
    }

    public Run activeRun() {
        return progress.run != null && progress.run.active ? progress.run : null;
    }

    public void handle(int cmd, byte[] body) throws IOException {
        synchronized (player) {
            progress.normalize();
            switch (cmd) {
                case ChallengeHorizOpcodes.GetDataCsReq -> handleGetData();
                case ChallengeHorizOpcodes.GetCurCsReq -> handleGetCur();
                case ChallengeHorizOpcodes.StartRunCsReq -> handleStartRun(ChallengeHorizCodecs.decodeStartRun(body));
                case ChallengeHorizOpcodes.ReplaceSquadCsReq -> handleReplaceSquad(ChallengeHorizCodecs.decodeReplaceSquad(body));
                case ChallengeHorizOpcodes.SetNodeLineupCsReq -> handleSetNodeLineup(ChallengeHorizCodecs.decodeSetNodeLineup(body));
                case ChallengeHorizOpcodes.CheckNodeStartCsReq -> handleCheckNodeStart(ChallengeHorizCodecs.decodeCheckNodeStart(body));
                case ChallengeHorizOpcodes.StartNodeCsReq -> handleStartNode(ChallengeHorizCodecs.decodeStartNode(body));
                case ChallengeHorizOpcodes.LeaveNodeCsReq -> handleLeaveNode();
                case ChallengeHorizOpcodes.RestartRunCsReq -> handleRestartRun();
                case ChallengeHorizOpcodes.RollbackNodeCsReq -> handleRollbackNode(ChallengeHorizCodecs.decodeRollbackNode(body));
                case ChallengeHorizOpcodes.FinishRunCsReq -> handleFinishRun();
                case ChallengeHorizOpcodes.TakeStarRewardCsReq -> handleTakeStarReward(ChallengeHorizCodecs.decodeTakeStarReward(body));
                case ChallengeHorizOpcodes.ChooseAvatarBuffCsReq -> handleChooseAvatarBuff(ChallengeHorizCodecs.decodeChooseAvatarBuff(body));
                case ChallengeHorizOpcodes.RefreshAvatarBuffCsReq -> handleRefreshAvatarBuff();
                case ChallengeHorizOpcodes.SubmitPendingNodeCsReq -> handleSubmitPendingNode(ChallengeHorizCodecs.decodeSubmitPendingNode(body));
                case ChallengeHorizOpcodes.GetFriendHistoryCsReq -> handleGetFriendHistory(ChallengeHorizCodecs.decodeGetFriendHistory(body));
                case ChallengeHorizOpcodes.GetAssistAvatarsCsReq -> sendRaw(ChallengeHorizOpcodes.GetAssistAvatarsScRsp,
                        ChallengeHorizCodecs.encodeGetAssistAvatarsScRsp(0));
                case ChallengeHorizOpcodes.GetAssistRecordsCsReq -> sendRaw(ChallengeHorizOpcodes.GetAssistRecordsScRsp,
                        ChallengeHorizCodecs.encodeGetAssistRecordsScRsp(0, ChallengeHorizGameData.consts().friendHelpMax));
                case ChallengeHorizOpcodes.ReportAssistCsReq -> handleReportAssist(ChallengeHorizCodecs.decodeReportAssist(body));
                default -> throw new IOException("Unknown ChallengeHoriz command: " + cmd);
            }
        }
    }

    // --- RPC handlers ---

    private void handleGetData() {
        var summaries = new ArrayList<GroupHistory>();
        for (var g : ChallengeHorizGameData.groups()) {
            var h = progress.history(g.groupId);
            if (h == null) {
                h = new GroupHistory();
                h.groupId = g.groupId;
            }
            summaries.add(h);
        }
        var defGroup = ChallengeHorizGameData.defaultGroup();
        GroupHistory curHistory = null;
        if (defGroup != null) {
            curHistory = progress.history(defGroup.groupId);
            if (curHistory == null) {
                curHistory = new GroupHistory();
                curHistory.groupId = defGroup.groupId;
            }
        }
        sendRaw(ChallengeHorizOpcodes.GetDataScRsp,
                ChallengeHorizCodecs.encodeGetDataScRsp(0, progress.lastSetup, summaries, curHistory, activeRun()));
    }

    private void handleGetCur() {
        var run = activeRun();
        boolean inActiveArena = run != null && run.inNode && player.getInstance(ChallengeHorizInstance.class) != null;
        sendRaw(ChallengeHorizOpcodes.GetCurScRsp,
                ChallengeHorizCodecs.encodeGetCurScRsp(0, inActiveArena ? run : null));
    }

    private void handleStartRun(StartRunReq req) {
        if (player.isInBattle()) {
            sendRaw(ChallengeHorizOpcodes.StartRunScRsp, ChallengeHorizCodecs.encodeStartRunScRsp(1, null));
            return;
        }
        var group = req.groupId() > 0 ? ChallengeHorizGameData.group(req.groupId()) : ChallengeHorizGameData.defaultGroup();
        var map = ChallengeHorizGameData.resolveMap(group, req.mapId());
        var hard = map == null ? null : ChallengeHorizGameData.hardGroup(map.hardGroupId);
        if (group == null || map == null || hard == null) {
            sendRaw(ChallengeHorizOpcodes.StartRunScRsp, ChallengeHorizCodecs.encodeStartRunScRsp(1, null));
            return;
        }
        var parsedSquad = parseSquad(req.squad(), Math.max(hard.maxSquadSize, 32));
        if (parsedSquad == null || parsedSquad.isEmpty()) {
            sendRaw(ChallengeHorizOpcodes.StartRunScRsp, ChallengeHorizCodecs.encodeStartRunScRsp(1, null));
            return;
        }

        // If already in an arena from an earlier run, exit cleanly first
        if (activeRun() != null && activeRun().inNode) {
            exitNodeArena(activeRun(), true);
        }

        var run = new Run();
        run.active = true;
        run.groupId = group.groupId;
        run.mapId = map.mapId;
        run.refreshLeft = ChallengeHorizGameData.consts().resetTime;
        run.buffTriggerCount = 0;
        run.squad = parsedSquad;
        run.buffedAvatars = new ArrayList<>();
        run.nodePlans = new ArrayList<>();
        run.nodeResults = new ArrayList<>();

        // Grant initial pending avatar buff pick if configured
        if (ChallengeHorizGameData.consts().initBuffNum > 0 && hard.maxEnhanceCount > 0) {
            run.pendingBuff = rollPendingBuff(run, Set.of());
        }

        progress.run = run;
        var last = new LastSetup();
        last.groupId = group.groupId;
        last.mapId = map.mapId;
        for (var a : parsedSquad) last.squad.add(a.copy());
        progress.lastSetup = last;

        var history = progress.getOrCreateHistory(group.groupId);
        history.getOrCreateHardRecord(map.mapId).challengeTimes++;
        player.save();

        sendRaw(ChallengeHorizOpcodes.StartRunScRsp, ChallengeHorizCodecs.encodeStartRunScRsp(0, run));
    }

    private void handleReplaceSquad(ReplaceSquadReq req) {
        var run = activeRun();
        if (run == null || player.isInBattle()) {
            sendRaw(ChallengeHorizOpcodes.ReplaceSquadScRsp, ChallengeHorizCodecs.encodeReplaceSquadScRsp(1, null));
            return;
        }
        var map = ChallengeHorizGameData.map(run.mapId);
        var hard = map == null ? null : ChallengeHorizGameData.hardGroup(map.hardGroupId);
        int maxSize = hard == null ? 32 : Math.max(hard.maxSquadSize, 32);
        var parsedSquad = parseSquad(req.squad(), maxSize);
        if (parsedSquad == null || parsedSquad.isEmpty()) {
            sendRaw(ChallengeHorizOpcodes.ReplaceSquadScRsp, ChallengeHorizCodecs.encodeReplaceSquadScRsp(1, null));
            return;
        }
        run.squad = parsedSquad;
        var squadIds = new HashSet<Integer>();
        for (var a : run.squad) squadIds.add(a.id);

        // Remove buffed avatars no longer in squad
        run.buffedAvatars.removeIf(a -> a == null || !squadIds.contains(a.id));
        if (run.pendingBuff != null) {
            run.pendingBuff.candidates.removeIf(c -> c == null || !squadIds.contains(c.id));
            if (run.pendingBuff.candidates.isEmpty()) {
                run.pendingBuff = rollPendingBuff(run, Set.of());
            }
        }
        // Keep lastSetup in sync
        if (progress.lastSetup != null && progress.lastSetup.groupId == run.groupId && progress.lastSetup.mapId == run.mapId) {
            progress.lastSetup.squad.clear();
            for (var a : run.squad) progress.lastSetup.squad.add(a.copy());
        }
        player.save();
        sendRaw(ChallengeHorizOpcodes.ReplaceSquadScRsp, ChallengeHorizCodecs.encodeReplaceSquadScRsp(0, run));
    }

    private void handleSetNodeLineup(SetNodeLineupReq req) {
        var run = activeRun();
        if (run == null || req.plan() == null) {
            sendRaw(ChallengeHorizOpcodes.SetNodeLineupScRsp, ChallengeHorizCodecs.encodeSetNodeLineupScRsp(1));
            return;
        }
        var map = ChallengeHorizGameData.map(run.mapId);
        int nodeId = ChallengeHorizGameData.resolveNodeId(map, req.plan().nodeId);
        if (nodeId <= 0) {
            sendRaw(ChallengeHorizOpcodes.SetNodeLineupScRsp, ChallengeHorizCodecs.encodeSetNodeLineupScRsp(1));
            return;
        }
        if (req.plan().lineup == null || req.plan().lineup.isEmpty()) {
            run.nodePlans.removeIf(p -> p != null && p.nodeId == nodeId);
        } else {
            var validated = validateLineup(run, req.plan().lineup);
            if (validated == null) {
                sendRaw(ChallengeHorizOpcodes.SetNodeLineupScRsp, ChallengeHorizCodecs.encodeSetNodeLineupScRsp(1));
                return;
            }
            run.putPlan(new NodePlan(nodeId, validated));
        }
        player.save();
        sendRaw(ChallengeHorizOpcodes.SetNodeLineupScRsp, ChallengeHorizCodecs.encodeSetNodeLineupScRsp(0));
    }

    private void handleCheckNodeStart(CheckNodeStartReq req) {
        var run = activeRun();
        if (run == null) {
            sendRaw(ChallengeHorizOpcodes.CheckNodeStartScRsp, ChallengeHorizCodecs.encodeCheckNodeStartScRsp(1, List.of()));
            return;
        }
        var map = ChallengeHorizGameData.map(run.mapId);
        int rawNode = req.nodeId() > 0 ? req.nodeId() : (req.plan() == null ? 0 : req.plan().nodeId);
        int nodeId = ChallengeHorizGameData.resolveNodeId(map, rawNode);
        if (nodeId <= 0) {
            sendRaw(ChallengeHorizOpcodes.CheckNodeStartScRsp, ChallengeHorizCodecs.encodeCheckNodeStartScRsp(1, List.of()));
            return;
        }
        List<AvatarRef> lineup = (req.plan() != null && !req.plan().lineup.isEmpty())
                ? req.plan().lineup
                : (run.plan(nodeId) != null ? run.plan(nodeId).lineup : List.of());

        var conflicts = computeEnergyConflicts(run, nodeId, lineup);
        sendRaw(ChallengeHorizOpcodes.CheckNodeStartScRsp, ChallengeHorizCodecs.encodeCheckNodeStartScRsp(0, conflicts));
    }

    private void handleStartNode(StartNodeReq req) {
        var run = activeRun();
        if (run == null || player.isInBattle()) {
            sendRaw(ChallengeHorizOpcodes.StartNodeScRsp, ChallengeHorizCodecs.encodeStartNodeScRsp(1, null));
            return;
        }
        if (player.getInstance() != null && !(player.getInstance() instanceof ChallengeHorizInstance)) {
            sendRaw(ChallengeHorizOpcodes.StartNodeScRsp, ChallengeHorizCodecs.encodeStartNodeScRsp(1, null));
            return;
        }
        var group = ChallengeHorizGameData.group(run.groupId);
        var map = ChallengeHorizGameData.map(run.mapId);
        int rawNode = req.nodeId() > 0 ? req.nodeId() : (req.plan() == null ? 0 : req.plan().nodeId);
        int nodeId = ChallengeHorizGameData.resolveNodeId(map, rawNode);
        var maze = ChallengeHorizGameData.resolveMaze(map, nodeId);
        var arena = ChallengeHorizGameData.resolveArena(maze);
        if (group == null || map == null || maze == null || arena == null) {
            sendRaw(ChallengeHorizOpcodes.StartNodeScRsp, ChallengeHorizCodecs.encodeStartNodeScRsp(1, null));
            return;
        }
        if (!ChallengeHorizGameData.arePrerequisitesSatisfied(map, nodeId, run.clearedNodeIds())) {
            LunarCore.getLogger().warn("[ChallengeHoriz] StartNode rejected: prerequisites not met for map={} node={} cleared={}",
                    run.mapId, nodeId, run.clearedNodeIds());
            sendRaw(ChallengeHorizOpcodes.StartNodeScRsp, ChallengeHorizCodecs.encodeStartNodeScRsp(1, null));
            return;
        }

        List<AvatarRef> rawLineup = (req.plan() != null && !req.plan().lineup.isEmpty())
                ? req.plan().lineup
                : (run.plan(nodeId) != null ? run.plan(nodeId).lineup : null);
        var lineupRefs = validateLineup(run, rawLineup);
        if (lineupRefs == null || lineupRefs.isEmpty()) {
            LunarCore.getLogger().warn("[ChallengeHoriz] StartNode rejected: invalid/empty lineup for map={} node={} rawCount={}",
                    run.mapId, nodeId, rawLineup == null ? 0 : rawLineup.size());
            sendRaw(ChallengeHorizOpcodes.StartNodeScRsp, ChallengeHorizCodecs.encodeStartNodeScRsp(1, null));
            return;
        }

        // Save return state if entering from outside ChallengeHoriz arena
        if (!run.inNode) {
            run.returnEntryId = player.getEntryId();
            run.returnPos.set(player.getPos());
            run.returnRot.set(player.getRot());
            run.returnExtraLineup = player.getLineupManager().getCurrentExtraIndex();
        }

        run.putPlan(new NodePlan(nodeId, lineupRefs));
        run.activeNodeId = nodeId;
        run.activeMazeId = maze.mazeId;
        run.activeLineup = copyRefs(lineupRefs);
        run.defeated.clear();
        run.pendingNodeSettle = null;
        run.inNode = true;

        var avatarIds = new ArrayList<Integer>();
        for (var ref : lineupRefs) {
            GameAvatar av = resolvePlayableAvatar(ref.id);
            if (av == null) continue;
            // If the client picked a specific MultiPath ID (e.g. Trailblazer 8007/8008/8009 or March 7th 1224),
            // switch the avatar's active path to match before entering the arena.
            var mpExcel = GameData.getMultiplePathAvatarExcelMap().get(ref.id);
            if (mpExcel != null && player.getCurAvatarPathId(av.getAvatarId()) != ref.id) {
                player.setAvatarPath(ref.id);
            }
            avatarIds.add(av.getAvatarId());
        }
        if (avatarIds.isEmpty()) {
            sendRaw(ChallengeHorizOpcodes.StartNodeScRsp, ChallengeHorizCodecs.encodeStartNodeScRsp(1, null));
            return;
        }

        PlayerLineup lineup = player.getLineupManager().getExtraLineupByType(LINEUP_TYPE);
        lineup.replace(avatarIds);
        lineup.forEachAvatar(avatar -> {
            avatar.setCurrentHp(lineup, 10000);
            avatar.setCurrentSp(lineup, avatar.getMaxSp() / 2);
            avatar.save();
        });
        lineup.setMp(lineup.getMaxMp());
        lineup.save();
        player.getLineupManager().setCurrentExtraLineup(LINEUP_TYPE, false);

        setInstance(new ChallengeHorizInstance(player, this, group, map, maze, arena, run));
        boolean entered = player.enterScene(arena.entryId(), 0, true) && player.getEntryId() == arena.entryId();
        if (!entered) {
            run.inNode = false;
            run.activeNodeId = 0;
            run.activeMazeId = 0;
            setInstance(null);
            player.getLineupManager().setCurrentExtraLineup(run.returnExtraLineup, false);
            sendRaw(ChallengeHorizOpcodes.StartNodeScRsp, ChallengeHorizCodecs.encodeStartNodeScRsp(1, null));
            return;
        }

        run.startPos.set(player.getPos());
        run.startRot.set(player.getRot());
        run.savedMp = lineup.getMp();
        checkpoint();
        player.sendPacket(new PacketSyncLineupNotify(player.getCurrentLineup()));
        sendRaw(ChallengeHorizOpcodes.StartNodeScRsp, ChallengeHorizCodecs.encodeStartNodeScRsp(0, run));
    }

    private void handleLeaveNode() {
        var run = activeRun();
        if (run == null || player.isInBattle()) {
            sendRaw(ChallengeHorizOpcodes.LeaveNodeScRsp, ChallengeHorizCodecs.encodeLeaveNodeScRsp(1));
            return;
        }
        if (run.inNode) {
            exitNodeArena(run, true);
        }
        player.save();
        sendRaw(ChallengeHorizOpcodes.LeaveNodeScRsp, ChallengeHorizCodecs.encodeLeaveNodeScRsp(0));
    }

    private void handleRestartRun() {
        var run = activeRun();
        if (run == null || player.isInBattle()) {
            sendRaw(ChallengeHorizOpcodes.RestartRunScRsp, ChallengeHorizCodecs.encodeRestartRunScRsp(1, null));
            return;
        }
        if (run.inNode) {
            exitNodeArena(run, true);
        }
        var map = ChallengeHorizGameData.map(run.mapId);
        var hard = map == null ? null : ChallengeHorizGameData.hardGroup(map.hardGroupId);
        run.nodeResults.clear();
        run.buffedAvatars.clear();
        run.buffTriggerCount = 0;
        run.refreshLeft = ChallengeHorizGameData.consts().resetTime;
        run.pendingNodeSettle = null;
        run.defeated.clear();
        run.pendingBuff = (hard != null && hard.maxEnhanceCount > 0 && ChallengeHorizGameData.consts().initBuffNum > 0)
                ? rollPendingBuff(run, Set.of())
                : null;
        player.save();
        sendRaw(ChallengeHorizOpcodes.RestartRunScRsp, ChallengeHorizCodecs.encodeRestartRunScRsp(0, run));
    }

    private void handleRollbackNode(RollbackNodeReq req) {
        var run = activeRun();
        if (run == null || player.isInBattle() || req.nodeIds() == null || req.nodeIds().isEmpty()) {
            sendRaw(ChallengeHorizOpcodes.RollbackNodeScRsp, ChallengeHorizCodecs.encodeRollbackNodeScRsp(1));
            return;
        }
        var map = ChallengeHorizGameData.map(run.mapId);
        var toClear = ChallengeHorizGameData.collectRollbackCascade(map, req.nodeIds(), run.clearedNodeIds());
        if (toClear.isEmpty()) {
            sendRaw(ChallengeHorizOpcodes.RollbackNodeScRsp, ChallengeHorizCodecs.encodeRollbackNodeScRsp(1));
            return;
        }
        run.nodeResults.removeIf(r -> r != null && toClear.contains(r.nodeId));
        if (run.pendingNodeSettle != null && toClear.contains(run.pendingNodeSettle.nodeId)) {
            run.pendingNodeSettle = null;
        }
        player.save();
        sendRaw(ChallengeHorizOpcodes.SyncNotify, ChallengeHorizCodecs.encodeSyncNodeCleared(toClear));
        sendRaw(ChallengeHorizOpcodes.SyncNotify, ChallengeHorizCodecs.encodeSyncRun(run));
        sendRaw(ChallengeHorizOpcodes.RollbackNodeScRsp, ChallengeHorizCodecs.encodeRollbackNodeScRsp(0));
    }

    private void handleFinishRun() {
        var run = activeRun();
        if (run == null || player.isInBattle()) {
            sendRaw(ChallengeHorizOpcodes.FinishRunScRsp, ChallengeHorizCodecs.encodeFinishRunScRsp(1));
            return;
        }
        if (run.inNode) {
            exitNodeArena(run, true);
        }
        int finishedGroupId = run.groupId;
        int finishedMapId = run.mapId;
        var history = syncHistoryFromRun(run);

        run.active = false;
        progress.run = null;
        player.save();

        sendRaw(ChallengeHorizOpcodes.SyncNotify, ChallengeHorizCodecs.encodeSyncRunFinished(finishedGroupId, finishedMapId));
        if (history != null) {
            sendRaw(ChallengeHorizOpcodes.SyncNotify, ChallengeHorizCodecs.encodeSyncHistory(history));
        }
        sendRaw(ChallengeHorizOpcodes.FinishRunScRsp, ChallengeHorizCodecs.encodeFinishRunScRsp(0));
    }

    private void handleTakeStarReward(TakeStarRewardReq req) {
        var group = req.groupId() > 0 ? ChallengeHorizGameData.group(req.groupId()) : ChallengeHorizGameData.defaultGroup();
        if (group == null) {
            sendRaw(ChallengeHorizOpcodes.TakeStarRewardScRsp, ChallengeHorizCodecs.encodeTakeStarRewardScRsp(1, List.of()));
            return;
        }
        var history = progress.getOrCreateHistory(group.groupId);
        // Resolve whether regular (2000) or color (2100) line
        int reqLine = req.rewardLineGroupId();
        boolean isColor;
        int resolvedLineId;
        if (reqLine == group.colorRewardLineGroupId || reqLine == 2) {
            isColor = true;
            resolvedLineId = group.colorRewardLineGroupId;
        } else if (reqLine == group.regularRewardLineGroupId || reqLine == 0 || reqLine == 1) {
            isColor = false;
            resolvedLineId = group.regularRewardLineGroupId;
        } else {
            sendRaw(ChallengeHorizOpcodes.TakeStarRewardScRsp, ChallengeHorizCodecs.encodeTakeStarRewardScRsp(1, List.of()));
            return;
        }

        int earnedStars = isColor ? history.colorStarCount : history.regularStarCount;
        var taken = isColor ? history.takenColorStars : history.takenRegularStars;
        var rows = ChallengeHorizGameData.rewardLine(resolvedLineId);

        var bundles = new ArrayList<StarRewardBundle>();
        var grantMap = new ItemParamMap();
        for (var row : rows) {
            if (row.starCount > earnedStars || taken.contains(row.starCount)) continue;
            var bundleItems = new ArrayList<GameItem>();
            RewardExcel excel = GameData.getRewardExcelMap().get(row.rewardId);
            if (excel != null && excel.getRewards() != null) {
                for (var entry : excel.getRewards().int2IntEntrySet()) {
                    if (entry.getIntKey() > 0 && entry.getIntValue() > 0) {
                        grantMap.add(entry.getIntKey(), entry.getIntValue());
                        bundleItems.add(new GameItem(entry.getIntKey(), entry.getIntValue()));
                    }
                }
            }
            taken.add(row.starCount);
            bundles.add(new StarRewardBundle(row.starCount, bundleItems));
        }

        if (!grantMap.isEmpty() && player.getInventory() != null) {
            player.getInventory().addItems(grantMap, false);
        }
        if (!bundles.isEmpty()) {
            Collections.sort(taken);
            player.save();
            sendRaw(ChallengeHorizOpcodes.SyncNotify, ChallengeHorizCodecs.encodeSyncHistory(history));
        }
        sendRaw(ChallengeHorizOpcodes.TakeStarRewardScRsp, ChallengeHorizCodecs.encodeTakeStarRewardScRsp(0, bundles));
    }

    private void handleChooseAvatarBuff(ChooseAvatarBuffReq req) {
        var run = activeRun();
        if (run == null || req.avatar() == null || req.avatar().id <= 0) {
            sendRaw(ChallengeHorizOpcodes.ChooseAvatarBuffScRsp, ChallengeHorizCodecs.encodeChooseAvatarBuffScRsp(1, null));
            return;
        }
        AvatarRef chosen = null;
        if (run.pendingBuff != null && run.pendingBuff.candidates != null) {
            for (var c : run.pendingBuff.candidates) {
                if (c != null && c.sameAvatar(req.avatar())) {
                    chosen = c.copy();
                    break;
                }
            }
        }
        if (chosen == null) {
            for (var s : run.squad) {
                if (s != null && s.sameAvatar(req.avatar())) {
                    chosen = s.copy();
                    break;
                }
            }
        }
        if (chosen == null) {
            sendRaw(ChallengeHorizOpcodes.ChooseAvatarBuffScRsp, ChallengeHorizCodecs.encodeChooseAvatarBuffScRsp(1, null));
            return;
        }
        boolean already = false;
        for (var b : run.buffedAvatars) {
            if (b != null && b.sameAvatar(chosen)) {
                already = true;
                break;
            }
        }
        if (!already) run.buffedAvatars.add(chosen);
        run.buffTriggerCount++;
        run.pendingBuff = null;
        player.save();
        sendRaw(ChallengeHorizOpcodes.ChooseAvatarBuffScRsp, ChallengeHorizCodecs.encodeChooseAvatarBuffScRsp(0, run));
    }

    private void handleRefreshAvatarBuff() {
        var run = activeRun();
        if (run == null || run.pendingBuff == null || run.refreshLeft <= 0) {
            sendRaw(ChallengeHorizOpcodes.RefreshAvatarBuffScRsp, ChallengeHorizCodecs.encodeRefreshAvatarBuffScRsp(1, 0, null));
            return;
        }
        var previousIds = new HashSet<Integer>();
        for (var c : run.pendingBuff.candidates) if (c != null) previousIds.add(c.id);
        run.refreshLeft--;
        run.pendingBuff = rollPendingBuff(run, previousIds);
        player.save();
        sendRaw(ChallengeHorizOpcodes.RefreshAvatarBuffScRsp,
                ChallengeHorizCodecs.encodeRefreshAvatarBuffScRsp(0, run.refreshLeft, run.pendingBuff));
    }

    private void handleSubmitPendingNode(SubmitPendingNodeReq req) {
        var run = activeRun();
        if (run == null || run.pendingNodeSettle == null) {
            sendRaw(ChallengeHorizOpcodes.SubmitPendingNodeScRsp, ChallengeHorizCodecs.encodeSubmitPendingNodeScRsp(1));
            return;
        }
        var pending = run.pendingNodeSettle;
        run.pendingNodeSettle = null;
        if (req.isOverride() && pending.newResult != null) {
            run.putResult(pending.newResult.copy());
            var history = syncHistoryFromRun(run);
            player.save();
            sendRaw(ChallengeHorizOpcodes.SyncNotify, ChallengeHorizCodecs.encodeSyncNodeSettled(pending.newResult));
            sendRaw(ChallengeHorizOpcodes.SyncNotify, ChallengeHorizCodecs.encodeSyncRun(run));
            if (history != null) {
                sendRaw(ChallengeHorizOpcodes.SyncNotify, ChallengeHorizCodecs.encodeSyncHistory(history));
            }
        } else {
            player.save();
            sendRaw(ChallengeHorizOpcodes.SyncNotify, ChallengeHorizCodecs.encodeSyncRun(run));
        }
        sendRaw(ChallengeHorizOpcodes.SubmitPendingNodeScRsp, ChallengeHorizCodecs.encodeSubmitPendingNodeScRsp(0));
    }

    private void handleGetFriendHistory(GetFriendHistoryReq req) {
        var group = req.groupId() > 0 ? ChallengeHorizGameData.group(req.groupId()) : ChallengeHorizGameData.defaultGroup();
        int gid = group == null ? req.groupId() : group.groupId;
        GroupHistory targetHistory = null;
        if (req.uid() == 0 || req.uid() == player.getUid()) {
            targetHistory = progress.history(gid);
        } else if (LunarCore.getGameServer() != null) {
            var other = LunarCore.getGameServer().getOnlinePlayerByUid(req.uid());
            if (other != null) targetHistory = other.getChallengeHorizProgress().history(gid);
        }
        if (targetHistory == null && gid > 0) {
            targetHistory = new GroupHistory();
            targetHistory.groupId = gid;
        }
        sendRaw(ChallengeHorizOpcodes.GetFriendHistoryScRsp,
                ChallengeHorizCodecs.encodeGetFriendHistoryScRsp(0, req.uid(), targetHistory));
    }

    private void handleReportAssist(ReportAssistReq req) {
        progress.assistFlag = req.flag();
        player.save();
        sendRaw(ChallengeHorizOpcodes.ReportAssistScRsp, ChallengeHorizCodecs.encodeReportAssistScRsp(0));
    }

    // --- Battle finish & arena lifecycle ---

    public void onBattleFinish(ChallengeHorizInstance instance, Battle battle, BattleEndStatus result, BattleStatistics stats) {
        synchronized (player) {
            var run = activeRun();
            if (run == null || instance.run() != run || player.getInstance() != instance || !instance.owns(player.getScene())) {
                return;
            }
            if (result == BattleEndStatus.BATTLE_END_QUIT) {
                player.getCurrentLineup().setMp(run.savedMp);
                player.moveTo(run.startPos, run.startRot);
                player.sendPacket(new PacketSyncLineupNotify(player.getCurrentLineup()));
                return;
            }
            if (result != BattleEndStatus.BATTLE_END_WIN && result != BattleEndStatus.BATTLE_END_LOSE) {
                return;
            }

            var maze = instance.maze();
            var map = instance.map();
            var hard = ChallengeHorizGameData.hardGroup(map.hardGroupId);

            // Extract battle target progress reported by client (group 5)
            var btProgress = new HashMap<Integer, Integer>();
            if (stats != null && stats.hasBattleTargetInfo()) {
                for (var entry : stats.getBattleTargetInfo()) {
                    if (entry.getKey() == 5 && entry.hasValue()) {
                        for (var t : entry.getValue().getBattleTargetList()) {
                            btProgress.put(t.getId(), t.getProgress());
                        }
                    }
                }
            }

            boolean won = result == BattleEndStatus.BATTLE_END_WIN;
            int rounds = stats == null ? 0 : stats.getRoundCnt();
            int score = stats == null ? 0 : stats.getChallengeScore();

            int regProg = resolveTargetProgress(maze.regularTargetId, btProgress, rounds, score, won);
            int colProg = resolveTargetProgress(maze.colorTargetId, btProgress, rounds, score, won);
            boolean regDone = evaluateTarget(maze.regularTargetId, regProg, won);
            boolean colDone = regDone && evaluateTarget(maze.colorTargetId, colProg, won);

            if (won && battle != null) {
                for (var monster : battle.getNpcMonsters()) {
                    if (monster.getScene() != player.getScene() || monster.isAlive()
                            || instance.arena().groupId() != monster.getGroupId()) continue;
                    long key = ((long) monster.getGroupId() << 32) | Integer.toUnsignedLong(monster.getInstId());
                    if (!run.defeated.contains(key)) run.defeated.add(key);
                }
            }

            var nodeResult = new NodeResult();
            nodeResult.nodeId = run.activeNodeId;
            nodeResult.regularProgress = regProg;
            nodeResult.colorProgress = colProg;
            nodeResult.regularFinished = regDone;
            nodeResult.colorFinished = colDone;
            nodeResult.endStatus = regDone ? BattleEndStatus.BATTLE_END_WIN_VALUE : BattleEndStatus.BATTLE_END_LOSE_VALUE;
            nodeResult.lineup = snapshotLineup(run.activeLineup);
            if (!run.activeLineup.isEmpty()) nodeResult.mvp = run.activeLineup.get(0).copy();

            var oldResult = run.result(run.activeNodeId);
            if (regDone && oldResult != null && oldResult.regularFinished) {
                // Re-clear of an already-cleared node -> send PendingNode so client can choose Keep or Override
                var pending = new PendingNodeSettle();
                pending.nodeId = run.activeNodeId;
                pending.oldResult = oldResult.copy();
                pending.newResult = nodeResult.copy();
                run.pendingNodeSettle = pending;
                checkpoint();
                sendRaw(ChallengeHorizOpcodes.SyncNotify, ChallengeHorizCodecs.encodeSyncPendingNode(pending));
                return;
            }

            if (regDone) {
                run.putResult(nodeResult);
                var history = syncHistoryFromRun(run);
                boolean rolledNewBuff = false;
                if (hard != null && run.pendingBuff == null && run.buffedAvatars.size() < hard.maxEnhanceCount) {
                    var pb = rollPendingBuff(run, Set.of());
                    if (pb != null && !pb.candidates.isEmpty()) {
                        run.pendingBuff = pb;
                        rolledNewBuff = true;
                    }
                }
                checkpoint();
                sendRaw(ChallengeHorizOpcodes.SyncNotify, ChallengeHorizCodecs.encodeSyncNodeSettled(nodeResult));
                sendRaw(ChallengeHorizOpcodes.SyncNotify, ChallengeHorizCodecs.encodeSyncRun(run));
                if (history != null) {
                    sendRaw(ChallengeHorizOpcodes.SyncNotify, ChallengeHorizCodecs.encodeSyncHistory(history));
                }
                if (rolledNewBuff) {
                    sendRaw(ChallengeHorizOpcodes.SyncNotify, ChallengeHorizCodecs.encodeSyncPendingAvatarBuff(run.pendingBuff));
                }
            } else {
                checkpoint();
                sendRaw(ChallengeHorizOpcodes.SyncNotify, ChallengeHorizCodecs.encodeSyncNodeSettled(nodeResult));
            }
        }
    }

    public void restoreBeforeScene() {
        synchronized (player) {
            progress.normalize();
            var run = activeRun();
            if (run == null || !run.inNode || run.activeNodeId <= 0) return;
            var group = ChallengeHorizGameData.group(run.groupId);
            var map = ChallengeHorizGameData.map(run.mapId);
            var maze = ChallengeHorizGameData.resolveMaze(map, run.activeNodeId);
            var arena = ChallengeHorizGameData.resolveArena(maze);
            if (group == null || map == null || maze == null || arena == null || player.getEntryId() != arena.entryId()) {
                run.inNode = false;
                return;
            }
            var avatarIds = new ArrayList<Integer>();
            for (var ref : run.activeLineup) {
                if (ref == null) continue;
                GameAvatar av = resolvePlayableAvatar(ref.id);
                if (av != null) avatarIds.add(av.getAvatarId());
            }
            if (avatarIds.isEmpty()) {
                run.inNode = false;
                return;
            }
            var lineup = player.getLineupManager().getExtraLineupByType(LINEUP_TYPE);
            lineup.replace(avatarIds);
            player.getLineupManager().setCurrentExtraLineup(LINEUP_TYPE, false);
            lineup.setMp(run.savedMp);
            for (var actor : run.actors) {
                var avatar = player.getAvatarById(actor.id);
                if (avatar != null && lineup.getAvatars().contains(actor.id)) {
                    avatar.setCurrentHp(lineup, actor.hp);
                    avatar.setCurrentSp(lineup, actor.sp);
                }
            }
            setInstance(new ChallengeHorizInstance(player, this, group, map, maze, arena, run));
        }
    }

    public void onLogout() {
        synchronized (player) {
            checkpoint();
        }
    }

    public void onInstanceLeave(Run run) {
        synchronized (player) {
            if (!transitioning && progress.run == run && run.inNode) {
                checkpoint();
                run.inNode = false;
                run.activeNodeId = 0;
                run.activeMazeId = 0;
                player.save();
            }
        }
    }

    // --- Internal helpers ---

    private void exitNodeArena(Run run, boolean sendScenePacket) {
        int prevExtra = player.getLineupManager().getCurrentExtraIndex();
        int targetEntry = run.returnEntryId > 0 && GameData.getMapEntranceExcelMap().containsKey(run.returnEntryId)
                ? run.returnEntryId
                : ChallengeHorizGameData.consts().returnEntranceId;
        if (!GameData.getMapEntranceExcelMap().containsKey(targetEntry)) {
            targetEntry = emu.lunarcore.GameConstants.CHALLENGE_ENTRANCE;
        }
        player.getLineupManager().setCurrentExtraLineup(run.returnExtraLineup, false);
        setInstance(null);
        run.inNode = false;
        run.activeNodeId = 0;
        run.activeMazeId = 0;
        run.pendingNodeSettle = null;
        boolean loaded = player.enterScene(targetEntry, 0, sendScenePacket);
        if (!loaded) {
            player.getLineupManager().setCurrentExtraLineup(prevExtra, false);
        } else if (sendScenePacket) {
            player.sendPacket(new PacketSyncLineupNotify(player.getCurrentLineup()));
        }
    }

    private void setInstance(PlayerGameInstance instance) {
        boolean before = transitioning;
        transitioning = true;
        try {
            player.setInstance(instance);
        } finally {
            transitioning = before;
        }
    }

    private void checkpoint() {
        var run = activeRun();
        if (run == null) return;
        if (run.inNode && player.getLineupManager().getCurrentExtraIndex() == LINEUP_TYPE) {
            var lineup = player.getCurrentLineup();
            run.savedMp = lineup.getMp();
            run.actors.clear();
            for (int id : lineup.getAvatars()) {
                var avatar = player.getAvatarById(id);
                if (avatar != null) {
                    run.actors.add(new ActorState(id, avatar.getCurrentHp(lineup), avatar.getCurrentSp(lineup)));
                }
            }
        }
        player.save();
    }

    private GroupHistory syncHistoryFromRun(Run run) {
        var group = ChallengeHorizGameData.group(run.groupId);
        if (group == null) return null;
        var history = progress.getOrCreateHistory(group.groupId);
        var hr = history.getOrCreateHardRecord(run.mapId);

        int regStars = 0;
        int colStars = 0;
        for (var r : run.nodeResults) {
            if (r == null || !r.regularFinished) continue;
            regStars++;
            if (r.colorFinished) colStars++;
            // Keep best record per nodeId in HardRecord
            NodeResult existing = null;
            for (var n : hr.nodes) {
                if (n != null && n.nodeId == r.nodeId) { existing = n; break; }
            }
            if (existing == null || (!existing.colorFinished && r.colorFinished)
                    || (existing.colorFinished == r.colorFinished && r.colorProgress > existing.colorProgress)) {
                hr.nodes.removeIf(n -> n == null || n.nodeId == r.nodeId);
                hr.nodes.add(r.copy());
            }
        }
        // MaxRegularStarCountInAllMaps / MaxColorStarCountInAllMaps
        if (regStars > history.regularStarCount) history.regularStarCount = regStars;
        if (colStars > history.colorStarCount) history.colorStarCount = colStars;

        // Also recompute max across all HardRecords
        for (var rec : history.hardRecords) {
            if (rec == null) continue;
            int rCnt = 0, cCnt = 0;
            for (var n : rec.nodes) {
                if (n != null && n.regularFinished) {
                    rCnt++;
                    if (n.colorFinished) cCnt++;
                }
            }
            if (rCnt > history.regularStarCount) history.regularStarCount = rCnt;
            if (cCnt > history.colorStarCount) history.colorStarCount = cCnt;
        }

        if (history.regularStarCount >= ChallengeHorizGameData.consts().limitedBadgeGoldNum) {
            history.limitedBadgeGot = true;
        }
        if (history.colorStarCount >= ChallengeHorizGameData.consts().permanentBadgeColorNum) {
            history.permanentBadgeGot = true;
        }
        return history;
    }

    private emu.lunarcore.data.excel.SpecialAvatarExcel findSpecialAvatar(int requestedId) {
        if (requestedId <= 0) return null;
        var map = GameData.getSpecialAvatarExcelMap();
        var s = map.get(requestedId, player.getWorldLevel());
        if (s != null) return s;
        for (int wl = 6; wl >= 0; wl--) {
            s = map.get(requestedId, wl);
            if (s != null) return s;
        }
        return null;
    }

    private GameAvatar resolvePlayableAvatar(int requestedId) {
        if (requestedId <= 0) return null;
        GameAvatar owned = player.getAvatarById(requestedId);
        if (owned != null) return owned;
        var special = findSpecialAvatar(requestedId);
        if (special != null && special.getAvatarID() > 0) {
            return player.getAvatarById(special.getAvatarID());
        }
        return null;
    }

    private int canonicalAvatarId(int requestedId) {
        GameAvatar av = resolvePlayableAvatar(requestedId);
        if (av != null) return av.getAvatarId();
        var mp = GameData.getMultiplePathAvatarExcelMap().get(requestedId);
        if (mp != null) return mp.getBaseAvatarID();
        var special = findSpecialAvatar(requestedId);
        if (special != null && special.getAvatarID() > 0) return special.getAvatarID();
        return requestedId;
    }

    private List<AvatarRef> parseSquad(List<SquadMemberReq> members, int maxSize) {
        if (members == null || members.isEmpty() || members.size() > maxSize) return null;
        var result = new ArrayList<AvatarRef>();
        var seen = new HashSet<Integer>();
        for (var m : members) {
            if (m == null || m.avatar() == null || m.avatar().id <= 0) continue;
            int reqId = m.avatar().id;
            boolean valid = resolvePlayableAvatar(reqId) != null || findSpecialAvatar(reqId) != null;
            if (!valid) return null;
            if (!seen.add(reqId)) continue;
            int type = m.avatar().avatarType > 0 ? m.avatar().avatarType : 3;
            // Preserve the exact client-supplied avatar/path ID (e.g. 8007/8008/8009 for Trailblazer)
            // instead of collapsing it to baseAvatarID (8001), which would render Trailblazer as Lv.0.
            result.add(new AvatarRef(reqId, type, m.avatar().assistUid));
        }
        return result;
    }

    private List<AvatarRef> validateLineup(Run run, List<AvatarRef> raw) {
        if (raw == null || raw.isEmpty() || raw.size() > 4) return null;
        var squadExactIds = new HashSet<Integer>();
        var squadCanonicalIds = new HashSet<Integer>();
        for (var a : run.squad) {
            if (a == null) continue;
            squadExactIds.add(a.id);
            squadCanonicalIds.add(canonicalAvatarId(a.id));
        }
        var result = new ArrayList<AvatarRef>();
        var seenCanonical = new HashSet<Integer>();
        for (var ref : raw) {
            if (ref == null || ref.id <= 0) return null;
            int reqId = ref.id;
            if (resolvePlayableAvatar(reqId) == null) return null;
            int canon = canonicalAvatarId(reqId);
            if (!squadExactIds.isEmpty() && !squadExactIds.contains(reqId) && !squadCanonicalIds.contains(canon)) {
                return null;
            }
            if (!seenCanonical.add(canon)) return null;
            int type = ref.avatarType > 0 ? ref.avatarType : 3;
            result.add(new AvatarRef(reqId, type, ref.assistUid));
        }
        return result;
    }

    private Set<Integer> computeEnergyConflicts(Run run, int targetNodeId, List<AvatarRef> lineup) {
        var conflicts = new LinkedHashSet<Integer>();
        if (lineup == null || lineup.isEmpty()) return conflicts;
        int maxEnergy = Math.max(1, ChallengeHorizGameData.consts().avatarEnergy);
        for (var ref : lineup) {
            if (ref == null || ref.id <= 0) continue;
            int canon = canonicalAvatarId(ref.id);
            var usedInNodes = new ArrayList<Integer>();
            for (var r : run.nodeResults) {
                if (r == null || !r.regularFinished || r.nodeId == targetNodeId) continue;
                for (var snap : r.lineup) {
                    if (snap != null && (snap.avatarId == ref.id || canonicalAvatarId(snap.avatarId) == canon)) {
                        usedInNodes.add(r.nodeId);
                        break;
                    }
                }
            }
            if (usedInNodes.size() >= maxEnergy) {
                conflicts.addAll(usedInNodes);
            }
        }
        return conflicts;
    }

    private PendingBuff rollPendingBuff(Run run, Set<Integer> avoidIds) {
        var buffedIds = new HashSet<Integer>();
        for (var b : run.buffedAvatars) if (b != null) buffedIds.add(b.id);
        var preferred = new ArrayList<AvatarRef>();
        var fallback = new ArrayList<AvatarRef>();
        for (var s : run.squad) {
            if (s == null || s.id <= 0 || buffedIds.contains(s.id)) continue;
            if (avoidIds.contains(s.id)) fallback.add(s.copy());
            else preferred.add(s.copy());
        }
        if (preferred.isEmpty() && fallback.isEmpty()) return null;
        Collections.shuffle(preferred);
        Collections.shuffle(fallback);
        var pool = new ArrayList<AvatarRef>(preferred);
        pool.addAll(fallback);
        int limit = Math.max(1, ChallengeHorizGameData.consts().variableBuffNum);
        var pb = new PendingBuff();
        pb.refreshLeft = run.refreshLeft;
        for (int i = 0; i < Math.min(limit, pool.size()); i++) {
            pb.candidates.add(pool.get(i));
        }
        return pb;
    }

    private List<AvatarSnapshot> snapshotLineup(List<AvatarRef> refs) {
        var list = new ArrayList<AvatarSnapshot>();
        if (refs == null) return list;
        for (int i = 0; i < refs.size(); i++) {
            var ref = refs.get(i);
            if (ref == null) continue;
            GameAvatar avatar = resolvePlayableAvatar(ref.id);
            if (avatar == null) continue;
            var snap = new AvatarSnapshot();
            snap.avatarId = ref.id;
            snap.avatarType = ref.avatarType > 0 ? ref.avatarType : 3;
            snap.slot = i;
            snap.level = avatar.getLevel();
            snap.skinId = avatar.getData() != null ? avatar.getData().getSkinId() : 0;
            for (GameItem equip : avatar.getEquips().values()) {
                if (equip == null) continue;
                if (equip.getItemMainType() == ItemMainType.Equipment) {
                    snap.equipUniqueId = equip.getInternalUid();
                    snap.equipTid = equip.getItemId();
                    snap.equipLevel = equip.getLevel();
                    snap.equipPromotion = equip.getPromotion();
                    snap.equipRank = equip.getRank();
                } else if (equip.getItemMainType() == ItemMainType.Relic) {
                    var rs = new RelicSnapshot();
                    rs.slot = equip.getEquipSlot();
                    rs.uniqueId = equip.getInternalUid();
                    rs.tid = equip.getItemId();
                    rs.level = equip.getLevel();
                    rs.mainAffixId = equip.getMainAffix();
                    if (equip.getSubAffixes() != null) {
                        for (var af : equip.getSubAffixes()) {
                            if (af != null) rs.subAffixes.add(new RelicAffixSnapshot(af.getId(), af.getCount(), af.getStep()));
                        }
                    }
                    snap.relics.add(rs);
                }
            }
            list.add(snap);
        }
        return list;
    }

    private static int resolveTargetProgress(int targetId, Map<Integer, Integer> btProgress, int rounds, int score, boolean won) {
        if (targetId <= 0) return 0;
        if (btProgress.containsKey(targetId)) {
            int val = btProgress.get(targetId);
            if (targetId == 5007 || targetId == 5008) return Math.max(val, score);
            return val;
        }
        return switch (targetId) {
            case 5001, 5002, 5006 -> rounds;
            case 5003, 5004 -> won ? 3 : 0;
            case 5005 -> won ? 1 : 0;
            case 5007, 5008 -> score;
            default -> won ? 1 : 0;
        };
    }

    private static boolean evaluateTarget(int targetId, int progress, boolean won) {
        if (targetId <= 0) return won;
        var cfg = ChallengeHorizGameData.target(targetId);
        if (cfg == null) return won;
        if ("LessEqual".equalsIgnoreCase(cfg.paramType)) {
            return won && progress <= cfg.targetParam;
        }
        if ("GreaterEqual".equalsIgnoreCase(cfg.paramType)) {
            // Fiction (5007/5008) and Wave (5003/5004) settle by threshold even if battle ended on round expiry
            if (targetId == 5003 || targetId == 5004 || targetId == 5007 || targetId == 5008) {
                return progress >= cfg.targetParam;
            }
            return won && progress >= cfg.targetParam;
        }
        return won;
    }

    private static List<AvatarRef> copyRefs(List<AvatarRef> src) {
        var out = new ArrayList<AvatarRef>();
        if (src != null) for (var a : src) if (a != null) out.add(a.copy());
        return out;
    }

    private void sendRaw(int cmd, byte[] payload) {
        var packet = new BasePacket(cmd);
        packet.setData(payload);
        player.sendPacket(packet);
    }
}
