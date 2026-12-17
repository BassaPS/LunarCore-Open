package emu.lunarcore.game.challenge.tierce;

import java.io.IOException;
import java.util.*;
import emu.lunarcore.LunarCore;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.RewardExcel;
import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.challenge.ChallengeInstance;
import emu.lunarcore.game.challenge.ChallengeType;
import emu.lunarcore.game.inventory.ItemParamMap;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.player.PlayerGameInstance;
import emu.lunarcore.game.player.lineup.PlayerLineup;
import emu.lunarcore.game.scene.entity.EntityMonster;
import emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus;
import emu.lunarcore.proto.BattleStatisticsOuterClass.BattleStatistics;
import emu.lunarcore.proto.tierce4752.TierceProtocol4752.*;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.send.PacketSyncLineupNotify;
import us.hebi.quickbuf.ProtoMessage;
import us.hebi.quickbuf.RepeatedMessage;
import static emu.lunarcore.game.challenge.tierce.ChallengeTierceProgress.*;
import emu.lunarcore.server.packet.CmdId;

/** Three-stage reference port. Player is the single mutation/transition lock. */
public final class ChallengeTierceManager {
    public static final int[] LINEUPS = {1, 3, 4};
    private final Player player;
    private final ChallengeTierceProgress progress;
    private boolean transitioning;
    public ChallengeTierceManager(Player player) { this.player = player; this.progress = player.getChallengeTierceProgress(); }
    public Run run() { return progress.run != null && progress.run.active ? progress.run : null; }
    public void handle(int command, byte[] body) throws IOException {
        synchronized (player) {
            switch (command) {
                case CmdId.GetChallengeTierceDataCsReq -> {
                    GetChallengeTierceDataCsReq.parseFrom(body); var response = GetChallengeTierceDataScRsp.newInstance();
                    for (var history : progress.histories) if (validSlots(history.stages) && validSlots(history.editors)) response.addChallengeInfoList(NativeTierce4752.history(player, history));
                    send(CmdId.GetChallengeTierceDataScRsp, response);
                }
                case CmdId.GetChallengeTierceControllerCsReq -> {
                    GetChallengeTierceControllerCsReq.parseFrom(body); var response = GetChallengeTierceControllerScRsp.newInstance(); var run = run();
                    if (run != null && player.getInstance(ChallengeTierceInstance.class) != null)
                        response.setChallengeTierceInfo(NativeTierce4752.current(player, run)).setOHPGEHKFABM(NativeTierce4752.record(run, progress.history(run.challengeId)));
                    send(CmdId.GetChallengeTierceControllerScRsp, response);
                    if (run != null && run.stageComplete && player.getInstance(ChallengeTierceInstance.class) != null) {
                        var h = progress.history(run.challengeId);
                        notifySettle(run, new SettleOutcome(null, 0, h != null && h.passed, 0));
                    }
                }
                case CmdId.SetChallengeTierceLineupCsReq -> {
                    var request = SetChallengeTierceLineupCsReq.parseFrom(body); var stages = parseStages(request.getStageInfoList());
                    int code = player.isInBattle() || run() != null || ChallengeTierceGameData.row(request.getChallengeId()) == null || stages == null ? 1 : 0;
                    if (code == 0) { var history = history(request.getChallengeId()); history.editors = copies(stages); player.save(); }
                    send(CmdId.SetChallengeTierceLineupScRsp, SetChallengeTierceLineupScRsp.newInstance().setRetcode(code));
                }
                case CmdId.StartChallengeTierceCsReq -> {
                    var request = StartChallengeTierceCsReq.parseFrom(body); int code = start(request);
                    var response = StartChallengeTierceScRsp.newInstance().setRetcode(code);
                    if (code == 0) response.setChallengeTierceInfo(NativeTierce4752.current(player, run())).setScene(NativeTierce4752.scene(player));
                    send(CmdId.StartChallengeTierceScRsp, response);
                }
                case CmdId.ConfirmChallengeTierceStageSettleCsReq -> {
                    ConfirmChallengeTierceStageSettleCsReq.parseFrom(body); var run = run();
                    int code = run == null || !run.stageComplete || player.isInBattle() ? 1 : 0;
                    if (code == 0 && !run.confirmed) { run.confirmed = true; player.save(); }
                    send(CmdId.ConfirmChallengeTierceStageSettleScRsp, ConfirmChallengeTierceStageSettleScRsp.newInstance().setRetcode(code));
                }
                case CmdId.StartNextChallengeTierceCsReq -> {
                    StartNextChallengeTierceCsReq.parseFrom(body); int code = next();
                    var response = StartNextChallengeTierceScRsp.newInstance().setRetcode(code);
                    if (code == 0) {
                        // Native Next switches the cached party without re-reading its lineup_list.
                        player.sendPacket(new PacketSyncLineupNotify(player.getCurrentLineup()));
                        response.setChallengeTierceInfo(NativeTierce4752.current(player, run())).setScene(NativeTierce4752.scene(player));
                    }
                    send(CmdId.StartNextChallengeTierceScRsp, response);
                }
                case CmdId.RestartChallengeTierceCsReq -> {
                    RestartChallengeTierceCsReq.parseFrom(body); int code = restart();
                    var response = RestartChallengeTierceScRsp.newInstance().setRetcode(code);
                    if (code == 0) {
                        player.sendPacket(new PacketSyncLineupNotify(player.getCurrentLineup()));
                        response.setGFACJIPNIAN(NativeTierce4752.scene(player));
                    }
                    send(CmdId.RestartChallengeTierceScRsp, response);
                }
                case CmdId.LeaveChallengeTierceCsReq -> {
                    LeaveChallengeTierceCsReq.parseFrom(body); int code = leave();
                    send(CmdId.LeaveChallengeTierceScRsp, LeaveChallengeTierceScRsp.newInstance().setRetcode(code));
                }
                default -> throw new IOException("Unknown Tierce command");
            }
        }
    }
    private void send(int command, ProtoMessage<?> message) { var packet = new BasePacket(command); packet.setData(message); player.sendPacket(packet); }
    private static boolean validSlots(List<Stage> stages) { return stages != null && stages.size() == 3 && stages.stream().allMatch(Objects::nonNull); }
    private static List<Stage> copies(List<Stage> stages) { return stages.stream().map(Stage::copy).collect(java.util.stream.Collectors.toCollection(ArrayList::new)); }
    private boolean validRoster(List<Integer> roster) {
        if (roster == null || roster.isEmpty() || roster.size() > 4) return false;
        var canonical = new HashSet<Integer>();
        for (int id : roster) { var avatar = id <= 0 ? null : player.getAvatarById(id); if (avatar == null || !canonical.add(avatar.getAvatarId())) return false; }
        return true;
    }
    private List<Stage> parseStages(RepeatedMessage<ChallengeTierceStageLineupInfo> infos) {
        if (infos.length() != 3) return null;
        var stages = new ArrayList<Stage>();
        for (var info : infos) {
            var stage = new Stage(); stage.buffId = info.getBuffId();
            if (stage.buffId != 0 && GameData.getMazeBuffExcelMap().get(stage.buffId, 1) == null) return null;
            for (var avatar : info.getLineup()) {
                // Current owned enhanced avatars use6; do not confuse them with type1 trial avatars.
                if (avatar.getAvatarTypeValue() != 3 && avatar.getAvatarTypeValue() != 6 || avatar.getAssistUid() != 0) return null;
                stage.roster.add(avatar.getId());
            }
            if (!validRoster(stage.roster)) return null; stages.add(stage);
        }
        return stages;
    }
    private History history(int id) {
        var value = progress.history(id);
        if (value == null) { value = new History(); value.challengeId = id; progress.histories.add(value); }
        return value;
    }
    private int start(StartChallengeTierceCsReq request) {
        if (player.isInBattle() || player.getInstance() != null || run() != null || progress.schemaVersion != 1) return 1;
        var plan = ChallengeTierceGameData.resolve(request.getChallengeId()); if (plan == null) return 1;
        int index = request.getIsSingleStage() ? request.getStageIndex() : 0; if (index < 0 || index > 2) return 1;
        List<Stage> stages;
        var saved = progress.history(request.getChallengeId());
        if (request.getStageInfoList().length() != 0) stages = parseStages(request.getStageInfoList());
        else if (request.getIsSingleStage() && saved != null && validSlots(saved.editors) && validSlots(saved.stages)) {
            stages = new ArrayList<>(); for (int i = 0; i < 3; i++) stages.add((saved.editors.get(i).roster.isEmpty() ? saved.stages.get(i) : saved.editors.get(i)).copy());
        } else return 1;
        if (!validSlots(stages) || !validRoster(stages.get(index).roster)
                || !request.getIsSingleStage() && stages.stream().anyMatch(s -> !validRoster(s.roster))) return 1;
        var next = new Run(); next.challengeId = request.getChallengeId(); next.stageIndex = index; next.singleStage = request.getIsSingleStage();
        next.stages = copies(stages);
        for (int i = 0; i < 3; i++) {
            var stage = next.stages.get(i); stage.score = 0; stage.cycles = 0; stage.deaths = 0; stage.endStatus = 0; stage.lastBattleEndStatus = 0; stage.cleared = false; stage.targets.clear();
            if (next.singleStage && i != index && saved != null) next.stages.set(i, saved.stages.get(i).copy());
        }
        next.returnEntryId = player.getEntryId(); next.returnPos.set(player.getPos()); next.returnRot.set(player.getRot());
        next.returnExtraLineup = player.getLineupManager().getCurrentExtraIndex();
        var previous = progress.run; var snapshot = new RosterSnapshot(); progress.run = next;
        if (!enterStage(plan, next, index, true)) { progress.run = previous; snapshot.restore(); return 1; }
        commitPreparedHealth(true);
        history(next.challengeId).editors = copies(stages); checkpoint(); return 0;
    }
    private final class RosterSnapshot {
        final List<List<Integer>> rosters = new ArrayList<>(); final List<Integer> leaders = new ArrayList<>(), mp = new ArrayList<>();
        final Map<Integer, int[]> actors = new HashMap<>(); final int current = player.getLineupManager().getCurrentExtraIndex();
        RosterSnapshot() {
            for (int type : LINEUPS) { var lineup = player.getLineupManager().getExtraLineupByType(type); rosters.add(new ArrayList<>(lineup.getAvatars())); leaders.add(lineup.getLeader()); mp.add(lineup.getMp()); }
            var ids = new HashSet<Integer>(); rosters.forEach(ids::addAll); if (progress.run != null) progress.run.stages.forEach(stage -> ids.addAll(stage.roster));
            var lineup = player.getLineupManager().getExtraLineupByType(LINEUPS[0]);
            for (int id : ids) { var avatar = player.getAvatarById(id); if (avatar != null) actors.put(id, new int[]{avatar.getCurrentHp(lineup), avatar.getCurrentSp(lineup)}); }
        }
        void restore() {
            for (int i = 0; i < 3; i++) { var lineup = player.getLineupManager().getExtraLineupByType(LINEUPS[i]); lineup.getAvatars().clear(); lineup.getAvatars().addAll(rosters.get(i)); lineup.setLeader(leaders.get(i)); lineup.setMp(mp.get(i)); lineup.save(); }
            var lineup = player.getLineupManager().getExtraLineupByType(LINEUPS[0]);
            for (var entry : actors.entrySet()) { var avatar = player.getAvatarById(entry.getKey()); avatar.setCurrentHp(lineup, entry.getValue()[0]); avatar.setCurrentSp(lineup, entry.getValue()[1]); }
            player.getLineupManager().setCurrentExtraLineup(current, false);
        }
    }
    private boolean enterStage(ChallengeTierceGameData.Plan plan, Run run, int index) { return enterStage(plan, run, index, false); }
    private boolean enterStage(ChallengeTierceGameData.Plan plan, Run run, int index, boolean initializeAll) {
        int oldIndex = run.stageIndex; var oldInstance = player.getInstance(); var oldPos = player.getPos().clone(); var oldRot = player.getRot().clone();
        var snapshot = new RosterSnapshot(); run.stageIndex = index; boolean loaded = false;
        try {
            for (int i = 0; i < 3; i++) { var lineup = player.getLineupManager().getExtraLineupByType(LINEUPS[i]); lineup.getAvatars().clear(); lineup.getAvatars().addAll(run.stages.get(i).roster); lineup.setLeader(0); lineup.save(); }
            // Start sends all three parties to the client. Prepare future parties before it caches them.
            for (int i = 0; i < 3; i++) if (initializeAll || i == index) {
                var prepared = player.getLineupManager().getExtraLineupByType(LINEUPS[i]);
                prepared.forEachAvatar(avatar -> { avatar.setCurrentHp(prepared, 10000); avatar.setCurrentSp(prepared, avatar.getMaxSp() / 2); }); prepared.setMp(prepared.getMaxMp());
            }
            player.getLineupManager().setCurrentExtraLineup(LINEUPS[index], false); var lineup = player.getCurrentLineup();
            setInstance(new ChallengeTierceInstance(player, this, plan, run));
            loaded = player.enterScene(plan.nodes().get(index).entry(), 0, false)
                    && player.getEntryId() == plan.nodes().get(index).entry();
            if (!loaded) return false;
            run.startPos.set(player.getPos()); run.startRot.set(player.getRot()); run.savedMp = lineup.getMp(); return true;
        } finally {
            if (!loaded) { run.stageIndex = oldIndex; setInstance(oldInstance); snapshot.restore(); player.getPos().set(oldPos); player.getRot().set(oldRot); }
        }
    }
    /** Commit prepared extra-lineup health only after entry succeeded; failed transitions stay rollback-only. */
    private void commitPreparedHealth(boolean allParties) {
        var run = run(); if (run == null) return;
        var saved = new HashSet<Integer>();
        for (int i = 0; i < 3; i++) if (allParties || i == run.stageIndex) {
            var lineup = player.getLineupManager().getExtraLineupByType(LINEUPS[i]); lineup.save();
            for (int id : lineup.getAvatars()) { var avatar = player.getAvatarById(id); if (avatar != null && saved.add(avatar.getAvatarId())) avatar.save(); }
        }
    }
    private void setInstance(PlayerGameInstance instance) { boolean before = transitioning; transitioning = true; try { player.setInstance(instance); } finally { transitioning = before; } }
    private int next() {
        var run = run(); if (run == null || player.isInBattle() || !run.stageComplete || run.failed || run.singleStage || run.stageIndex >= 2) return 1;
        var plan = ChallengeTierceGameData.resolve(run.challengeId); if (plan == null) return 1;
        // Stage-specific loader must see fresh completion state during Scene construction.
        boolean complete = run.stageComplete, confirmed = run.confirmed; var defeated = new ArrayList<>(run.defeated);
        run.stageComplete = false; run.confirmed = false; run.defeated.clear();
        if (!enterStage(plan, run, run.stageIndex + 1)) { run.stageComplete = complete; run.confirmed = confirmed; run.defeated = defeated; return 1; }
        commitPreparedHealth(false);
        checkpoint(); return 0;
    }
    private int restart() {
        var run = run(); if (run == null || player.isInBattle()) return 1;
        var plan = ChallengeTierceGameData.resolve(run.challengeId); if (plan == null) return 1;
        var before = run.stages.get(run.stageIndex).copy(); var defeated = new ArrayList<>(run.defeated);
        boolean complete = run.stageComplete, failed = run.failed, confirmed = run.confirmed;
        var retry = new Stage(); retry.roster = new ArrayList<>(before.roster); retry.buffId = before.buffId;
        run.stages.set(run.stageIndex, retry); run.defeated.clear(); run.stageComplete = false; run.failed = false; run.confirmed = false;
        if (!enterStage(plan, run, run.stageIndex)) { run.stages.set(run.stageIndex, before); run.defeated = defeated; run.stageComplete = complete; run.failed = failed; run.confirmed = confirmed; return 1; }
        commitPreparedHealth(false);
        checkpoint(); return 0;
    }
    private int leave() {
        var run = run(); if (run == null || player.isInBattle()) return 1;
        var plan = ChallengeTierceGameData.resolve(run.challengeId); if (plan == null) return 1;
        int current = player.getLineupManager().getCurrentExtraIndex(); var instance = player.getInstance();
        player.getLineupManager().setCurrentExtraLineup(run.returnExtraLineup, false); boolean loaded;
        try { loaded = player.enterScene(plan.lobby(), 0, true); }
        catch (RuntimeException failure) { player.getLineupManager().setCurrentExtraLineup(current, false); throw failure; }
        if (!loaded) { player.getLineupManager().setCurrentExtraLineup(current, false); return 1; }
        run.active = false; setInstance(null); player.save(); return 0;
    }
    public void restoreBeforeScene() {
        synchronized (player) {
            var run = run(); if (run == null || progress.schemaVersion != 1 || !validSlots(run.stages) || run.stageIndex < 0 || run.stageIndex > 2) return;
            var plan = ChallengeTierceGameData.resolve(run.challengeId);
            if (plan == null || player.getEntryId() != plan.nodes().get(run.stageIndex).entry() || !validRoster(run.stages.get(run.stageIndex).roster)) return;
            for (int i = 0; i < 3; i++) { var lineup = player.getLineupManager().getExtraLineupByType(LINEUPS[i]); lineup.getAvatars().clear(); lineup.getAvatars().addAll(run.stages.get(i).roster); lineup.setLeader(0); }
            player.getLineupManager().setCurrentExtraLineup(LINEUPS[run.stageIndex], false); var lineup = player.getCurrentLineup(); lineup.setMp(run.savedMp);
            for (var actor : run.actors) { var avatar = player.getAvatarById(actor.id); if (avatar != null && lineup.getAvatars().contains(actor.id)) { avatar.setCurrentHp(lineup, actor.hp); avatar.setCurrentSp(lineup, actor.sp); } }
            setInstance(new ChallengeTierceInstance(player, this, plan, run));
        }
    }
    private void checkpoint() {
        var run = run(); if (run == null) return;
        if (player.getLineupManager().getCurrentExtraIndex() == LINEUPS[run.stageIndex]) {
            var lineup = player.getCurrentLineup(); run.savedMp = lineup.getMp(); run.actors.clear();
            for (int id : lineup.getAvatars()) { var avatar = player.getAvatarById(id); if (avatar != null) run.actors.add(new Actor(id, avatar.getCurrentHp(lineup), avatar.getCurrentSp(lineup))); }
        }
        player.save();
    }
    public void onLogout() { synchronized (player) { checkpoint(); } }
    public void onInstanceLeave(Run run) { synchronized (player) { if (!transitioning && progress.run == run && run.active) { checkpoint(); run.active = false; player.save(); } } }
    public int totalScore(Run run) { return run.stages.stream().mapToInt(stage -> stage.score).sum(); }
    public int totalCycles(Run run) { return run.stages.stream().mapToInt(stage -> stage.cycles).sum(); }
    public void onBattleFinish(ChallengeTierceInstance instance, Battle battle, BattleEndStatus result, BattleStatistics stats) {
        synchronized (player) {
            var run = run(); if (run == null || instance.run() != run || player.getInstance() != instance || !instance.owns(player.getScene()) || run.stageComplete) return;
            var stage = run.stages.get(run.stageIndex); var plan = instance.plan();
            if (result == BattleEndStatus.BATTLE_END_QUIT) { player.getCurrentLineup().setMp(run.savedMp); player.moveTo(run.startPos, run.startRot); player.sendPacket(new PacketSyncLineupNotify(player.getCurrentLineup())); return; }
            if (result != BattleEndStatus.BATTLE_END_WIN && result != BattleEndStatus.BATTLE_END_LOSE) return;
            boolean scored = plan.type() != ChallengeType.MEMORY;
            if (result == BattleEndStatus.BATTLE_END_WIN) for (var monster : battle.getNpcMonsters()) {
                if (monster.getScene() != player.getScene() || monster.isAlive() || instance.node().group() != monster.getGroupId() || !instance.node().monsters().containsKey(monster.getInstId())) continue;
                long key = ((long)monster.getGroupId() << 32) | Integer.toUnsignedLong(monster.getInstId()); if (!run.defeated.contains(key)) run.defeated.add(key);
            }
            long score = plan.type() == ChallengeType.STORY ? Math.max(0, Integer.toUnsignedLong(stats.getChallengeScore()) - (long) totalScore(run) + stage.score)
                    : plan.type() == ChallengeType.BOSS ? ChallengeInstance.calculateBossScore(stats) : 0;
            if (score > Integer.MAX_VALUE || score + totalScore(run) - (long)stage.score > Integer.MAX_VALUE || Integer.toUnsignedLong(stats.getRoundCnt()) > Integer.MAX_VALUE) return;
            stage.score = (int) score; stage.cycles = plan.type() == ChallengeType.MEMORY ? Math.max(stage.cycles, stats.getRoundCnt()) : 0;
            int deaths = 0; for (var avatar : stats.getBattleAvatarList()) if (avatar.getAvatarStatus().getLeftHp() <= 0) deaths++;
            if (stats.getEndReason() == emu.lunarcore.proto.BattleEndReasonOuterClass.BattleEndReason.BATTLE_END_REASON_ALL_DIE
                    && deaths == 0 && result == BattleEndStatus.BATTLE_END_LOSE) deaths = stage.roster.size();
            stage.deaths = Math.addExact(stage.deaths, deaths);
            stage.targets.clear(); int targetType = plan.type() == ChallengeType.STORY ? 5 : 1;
            for (var entry : stats.getBattleTargetInfo()) if (entry.getKey() == targetType) { stage.targets.clear(); for (var target : entry.getValue().getBattleTargetList()) stage.targets.add(new Target(target.getId(), target.getProgress(), target.getTotalProgress())); }
            boolean cleared = result == BattleEndStatus.BATTLE_END_WIN && instance.node().monsters().keySet().stream().allMatch(id -> run.defeated.contains(((long)instance.node().group() << 32) | Integer.toUnsignedLong(id))) || scored && result == BattleEndStatus.BATTLE_END_LOSE;
            if (!cleared && result == BattleEndStatus.BATTLE_END_WIN) { checkpoint(); return; }
            run.stageComplete = true; run.failed = !cleared; stage.cleared = cleared; stage.lastBattleEndStatus = result.getNumber();
            // PF/AS settle a completed scoring node even when combat ended in a loss, as in pinned M7H.
            // Keep the actual combat outcome separately; the wire value describes node completion.
            stage.endStatus = cleared ? BattleEndStatus.BATTLE_END_WIN_VALUE : result.getNumber();
            var outcome = cleared ? recordStage(plan, run) : SettleOutcome.NONE;
            checkpoint();
            notifySettle(run, outcome);
        }
    }
    private record SettleOutcome(ItemList clearReward, int rewardChallengeId, boolean includeBestRecord, int awardedMedalGroupId) {
        static final SettleOutcome NONE = new SettleOutcome(null, 0, false, 0);
    }
    private boolean hasAllGroupStars(int groupId) {
        if (player.getChallengeManager() == null) return false;
        boolean any = false;
        for (var excel : GameData.getChallengeExcelMap().values()) {
            if (excel.getGroupID() != groupId) continue;
            any = true;
            var h = player.getChallengeManager().getHistory().get(excel.getId());
            if (h == null || h.getTotalStars() < 3) return false;
        }
        return any;
    }
    private SettleOutcome recordStage(ChallengeTierceGameData.Plan plan, Run run) {
        var history = history(run.challengeId); var stage = run.stages.get(run.stageIndex); var old = history.stages.get(run.stageIndex);
        boolean wasPassed = history.passed;
        boolean better = !old.cleared || (plan.type() == ChallengeType.MEMORY
                ? stage.cycles < old.cycles || stage.cycles == old.cycles && stage.deaths < old.deaths
                : stage.score > old.score || stage.score == old.score && stage.deaths < old.deaths);
        if (better) history.stages.set(run.stageIndex, stage.copy());
        history.passed = history.stages.stream().allMatch(s -> s.cleared);
        int score = history.stages.stream().mapToInt(s -> s.score).sum(), cycles = history.stages.stream().mapToInt(s -> s.cycles).sum(), deaths = history.stages.stream().mapToInt(s -> s.deaths).sum();
        var targets = new ArrayList<Integer>(); for (int id : plan.row().targets) targets.add(id); if (plan.row().tierceTarget > 0) targets.add(plan.row().tierceTarget);
        for (int id : targets) {
            var target = GameData.getChallengeTargetExcelMap().get(id); if (target == null) continue;
            boolean achieved = switch (target.getChallengeTargetType()) {
                case ROUNDS_LEFT -> history.passed && plan.row().countDown - cycles >= target.getChallengeTargetParam1();
                case DEAD_AVATAR -> history.passed && deaths == 0;
                case TOTAL_SCORE -> score >= target.getChallengeTargetParam1();
                default -> false;
            };
            if (achieved && !history.finishedTargets.contains(id)) history.finishedTargets.add(id);
        }
        boolean finalSettle = run.singleStage || run.stageIndex >= 2;
        boolean includeBestRecord = history.passed && (!wasPassed || better);
        ItemList clearReward = null;
        int rewardChallengeId = 0;
        int awardedMedalGroupId = 0;
        if (history.passed) {
            // Sync shared 3-star record with the paired base challenge (MoC 12 / PF 4 / AS 4).
            if (player.getChallengeManager() != null) {
                int starMask = 0;
                for (int idx = 0; idx < plan.row().targets.length && idx < 3; idx++) {
                    if (history.finishedTargets.contains(plan.row().targets[idx])) starMask |= (1 << idx);
                }
                player.getChallengeManager().addHistory(plan.row().preId, starMask, score, false);
            }
            // First-clear stage reward: populates ChallengeTierceResultWindow RewardList on first pass.
            if (finalSettle && !history.clearRewardGranted && plan.pre().getRewardID() > 0 && player.getInventory() != null) {
                RewardExcel reward = GameData.getRewardExcelMap().get(plan.pre().getRewardID());
                if (reward != null && reward.getRewards() != null && !reward.getRewards().isEmpty()) {
                    var grantMap = new ItemParamMap();
                    var list = ItemList.newInstance();
                    for (var entry : reward.getRewards().int2IntEntrySet()) {
                        if (entry.getIntKey() > 0 && entry.getIntValue() > 0) {
                            grantMap.add(entry.getIntKey(), entry.getIntValue());
                            list.addItemList(Item.newInstance().setItemId(entry.getIntKey()).setNum(entry.getIntValue()));
                        }
                    }
                    if (!grantMap.isEmpty()) {
                        player.getInventory().addItems(grantMap, false);
                        clearReward = list;
                        rewardChallengeId = plan.row().preId;
                        history.clearRewardGranted = true;
                    }
                }
            }
            // Limited-time Medal (ChallengeTierceBadgeNoticeWindow): awarded on Prism Star clear.
            if (finalSettle && !history.badgeObtained && plan.row().tierceTarget > 0
                    && history.finishedTargets.contains(plan.row().tierceTarget)) {
                boolean unlockAll = LunarCore.getConfig() != null && LunarCore.getConfig().getServerOptions().unlockAllChallenges;
                if (unlockAll || hasAllGroupStars(plan.pre().getGroupID())) {
                    history.badgeObtained = true;
                    awardedMedalGroupId = plan.pre().getGroupID();
                }
            }
        }
        return new SettleOutcome(clearReward, rewardChallengeId, includeBestRecord, awardedMedalGroupId);
    }
    private void notifySettle(Run run, SettleOutcome outcome) {
        send(CmdId.ChallengeTierceSyncNotify, NativeTierce4752.settlement(player, run, progress.history(run.challengeId),
                outcome.clearReward(), outcome.rewardChallengeId(), outcome.includeBestRecord()));
        if (outcome.awardedMedalGroupId() > 0) {
            send(CmdId.ChallengeTierceSyncNotify, NativeTierce4752.medal(outcome.awardedMedalGroupId()));
        }
    }
}
