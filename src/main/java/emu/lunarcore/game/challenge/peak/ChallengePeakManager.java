package emu.lunarcore.game.challenge.peak;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

import emu.lunarcore.GameConstants;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.avatar.GameAvatar;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.inventory.ItemParamMap;
import emu.lunarcore.proto.ExtraLineupTypeOuterClass.ExtraLineupType;
import emu.lunarcore.proto.peak4752.PeakProtocol4752.*;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.Retcode;
import it.unimi.dsi.fastutil.ints.Int2LongMap;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import us.hebi.quickbuf.ProtoMessage;

/** Peak's records are independent of the three existing challenge modes. */
public final class ChallengePeakManager {
    private final Player player;
    private final ChallengePeakProgress progress;

    public ChallengePeakManager(Player player) {
        this.player = player;
        this.progress = player.getChallengePeakProgress();
    }

    public synchronized void restoreBeforeScene() {
        var run = progress.run;
        if (run == null || !run.active) return;
        var arena = ChallengePeakGameData.arena(run.levelId);
        var entry = GameData.getMapEntranceExcelMap().get(player.getEntryId());
        if (arena == null || entry == null || arena.entranceId() != player.getEntryId()
                || !ChallengePeakGameData.playable(run.levelId, run.hard) || !validRoster(run.lineup)) {
            run.active = false;
            player.save();
            return;
        }
        var lineup = player.getLineupManager().getExtraLineupByType(ExtraLineupType.LINEUP_CHALLENGE_VALUE);
        // Extra lineups are transient until loaded; the active run owns its latest checkpoint MP.
        // Bound against the restored roster, not a missing/stale extra lineup's old capacity.
        int maxMp = GameConstants.MAX_MP;
        for (int id : run.lineup) maxMp += GameConstants.BONUS_MAX_MP.get(id);
        lineup.setMp(Math.max(0, Math.min(run.savedMp, maxMp)));
        lineup.replace(run.lineup);
        player.getLineupManager().setCurrentExtraLineup(ExtraLineupType.LINEUP_CHALLENGE_VALUE, false);
        player.setInstance(new ChallengePeakInstance(player, this, run));
    }

    public synchronized int currentGroup() {
        if (available(progress.currentGroupId)) return progress.currentGroupId;
        return ChallengePeakGameData.groups().stream().filter(group -> available(group.ID)).mapToInt(group -> group.ID).max().orElse(0);
    }

    public boolean available(int groupId) {
        var group = ChallengePeakGameData.group(groupId);
        return group != null && Arrays.stream(group.PreLevelIDList).allMatch(id -> ChallengePeakGameData.playable(id, false))
                && ChallengePeakGameData.playable(group.BossLevelID, false) && ChallengePeakGameData.playable(group.BossLevelID, true);
    }

    public synchronized GetChallengePeakDataScRsp data() {
        var data = GetChallengePeakDataScRsp.newInstance().setCurrentPeakGroupId(currentGroup());
        for (var group : ChallengePeakGameData.groups()) if (available(group.ID)) data.addChallengePeakGroups(groupInfo(group.ID));
        return data;
    }

    public synchronized GetCurChallengePeakScRsp current() {
        var data = GetCurChallengePeakScRsp.newInstance();
        if (progress.run != null && progress.run.active) data.setHasPassed(true).setPeakId(progress.run.levelId).setBossBuffId(progress.run.buffId);
        return data;
    }

    public synchronized boolean easyUnlocked(int groupId) {
        var group = ChallengePeakGameData.group(groupId);
        if (group == null) return false;
        for (int id : group.PreLevelIDList) { var record = progress.record(id, false, false); if (record == null || !record.hasRecord) return false; }
        return true;
    }

    public synchronized boolean hard(int groupId) { return !easyUnlocked(groupId) || progress.group(groupId).hard; }

    public synchronized boolean setHard(int groupId, boolean hard) {
        if (!available(groupId)) return false;
        progress.group(groupId).hard = hard;
        player.save();
        return true;
    }

    public synchronized boolean setLineups(int groupId, Iterable<ChallengePeakLineup> lineups) {
        var group = ChallengePeakGameData.group(groupId);
        if (group == null || !available(groupId)) return false;
        List<ChallengePeakLineup> checked = new ArrayList<>();
        for (var lineup : lineups) {
            if (Arrays.stream(group.PreLevelIDList).noneMatch(id -> id == lineup.getPeakId())) return false;
            List<Integer> ids = new ArrayList<>(); for (int id : lineup.getPeakAvatarIdList()) ids.add(id);
            if (!ids.isEmpty() && !validRoster(ids)) return false;
            checked.add(lineup);
        }
        for (var lineup : checked) {
            var record = progress.record(lineup.getPeakId(), false, true);
            record.lineup = new ArrayList<>(); for (int id : lineup.getPeakAvatarIdList()) record.lineup.add(id);
        }
        progress.currentGroupId = groupId;
        player.save();
        notifyGroup(groupId);
        return true;
    }

    private List<Integer> owned(List<Integer> ids) { return ids == null ? List.of() : ids.stream().filter(id -> player.getAvatarById(id) != null).toList(); }
    private boolean validRoster(List<Integer> ids) { return ids != null && !ids.isEmpty() && ids.size() <= 4 && new HashSet<>(ids).size() == ids.size() && owned(ids).size() == ids.size(); }

    public synchronized Retcode start(int levelId, int buffId, List<Integer> requested) {
        var group = ChallengePeakGameData.groupFor(levelId);
        if (group == null || !available(group.ID)) return Retcode.CHALLENGE_NOT_EXIST;
        boolean hard = ChallengePeakGameData.isBoss(levelId) && hard(group.ID);
        if (!ChallengePeakGameData.playable(levelId, hard)) return Retcode.CHALLENGE_NOT_EXIST;
        var boss = ChallengePeakGameData.boss(levelId);
        if (buffId != 0 && (boss == null || Arrays.stream(boss.BuffList).noneMatch(id -> id == buffId))) return Retcode.FAIL;
        var record = progress.record(levelId, hard, false);
        List<Integer> team = requested.isEmpty() && record != null ? record.lineup : requested;
        if (!validRoster(team)) return Retcode.CHALLENGE_LINEUP_EMPTY;
        if (player.getBattle() != null) return Retcode.FAIL;
        var run = new ChallengePeakProgress.Run();
        run.active = true; run.levelId = levelId; run.groupId = group.ID; run.hard = hard; run.buffId = buffId;
        run.roundsKnown = true;
        run.lineup = new ArrayList<>(team);
        var lineup = player.getLineupManager().getExtraLineupByType(ExtraLineupType.LINEUP_CHALLENGE_VALUE);
        lineup.replace(run.lineup);
        if (lineup.getAvatars().isEmpty()) return Retcode.CHALLENGE_LINEUP_EMPTY;
        lineup.forEachAvatar(avatar -> { avatar.setCurrentHp(lineup, 10000); avatar.setCurrentSp(lineup, avatar.getMaxSp() / 2); });
        lineup.setMp(lineup.getMaxMp());
        player.getLineupManager().setCurrentExtraLineup(ExtraLineupType.LINEUP_CHALLENGE_VALUE, false);
        progress.run = run;
        player.setInstance(new ChallengePeakInstance(player, this, run));
        var arena = ChallengePeakGameData.arena(levelId);
        if (!player.enterScene(arena.entranceId(), 0, true)) {
            run.active = false;
            run.status = 3;
            player.setInstance(null);
            player.getLineupManager().setCurrentExtraLineup(0, false);
            player.save();
            return Retcode.CHALLENGE_NOT_EXIST;
        }
        run.startPos.set(player.getPos()); run.startRot.set(player.getRot()); run.savedMp = lineup.getMp();
        // replace() saved the old MP before this attempt was initialized. Persist the actual
        // checkpoint and only the selected avatars' extra HP/SP after entry has succeeded.
        lineup.save();
        lineup.forEachAvatar(avatar -> avatar.save());
        progress.currentGroupId = group.ID;
        record = progress.record(levelId, hard, true); record.lineup = new ArrayList<>(team); record.lastBuff = buffId;
        player.save();
        notifyGroup(group.ID);
        return Retcode.SUCC;
    }

    private record RestartAvatarState(GameAvatar avatar, int hp, int sp, Int2LongMap buffs) {}

    public synchronized Retcode restart() {
        var run = progress.run;
        var instance = player.getInstance(ChallengePeakInstance.class);
        if (run == null || !run.active || instance == null || instance.getRun() != run || player.getBattle() != null) return Retcode.FAIL;
        var lineup = player.getLineupManager().getExtraLineupByType(ExtraLineupType.LINEUP_CHALLENGE_VALUE);
        var previousRoster = new ArrayList<>(lineup.getAvatars());
        int previousExtra = player.getLineupManager().getCurrentExtraIndex();
        int previousMp = lineup.getMp();
        int previousLeader = lineup.getLeader();
        var avatars = new ArrayList<RestartAvatarState>();
        var affected = new HashSet<>(previousRoster); affected.addAll(run.lineup);
        for (int id : affected) {
            var avatar = player.getAvatarById(id);
            if (avatar == null) continue;
            synchronized (avatar.getBuffs()) {
                avatars.add(new RestartAvatarState(avatar, avatar.getCurrentHp(lineup), avatar.getCurrentSp(lineup), new Int2LongOpenHashMap(avatar.getBuffs())));
            }
        }
        var result = start(run.levelId, run.buffId, new ArrayList<>(run.lineup));
        if (result != Retcode.SUCC && progress.run != run) {
            // start() may fail after replacing the attempt. Reattach the same checkpoint;
            // do not reconstruct earned state or reactivate an unrelated game instance.
            progress.run = run;
            player.setInstance(instance);
            for (var saved : avatars) {
                saved.avatar().setCurrentHp(lineup, saved.hp());
                saved.avatar().setCurrentSp(lineup, saved.sp());
            }
            lineup.setMp(previousMp);
            lineup.replace(previousRoster, previousLeader);
            player.getLineupManager().setCurrentExtraLineup(previousExtra, false);
            for (var saved : avatars) {
                synchronized (saved.avatar().getBuffs()) {
                    saved.avatar().getBuffs().clear(); saved.avatar().getBuffs().putAll(saved.buffs());
                }
            }
            player.save();
        }
        return result;
    }

    public synchronized Retcode leave() {
        var run = progress.run;
        if (run == null || !run.active || player.getInstance(ChallengePeakInstance.class) == null) return Retcode.FAIL;
        if (player.getBattle() != null) return Retcode.FAIL;
        int groupId = run.groupId;
        int previousExtra = player.getLineupManager().getCurrentExtraIndex();
        player.getLineupManager().setCurrentExtraLineup(0, false);
        if (!player.enterScene(GameConstants.CHALLENGE_PEAK_ENTRANCE, 0, true)) {
            player.getLineupManager().setCurrentExtraLineup(previousExtra, false);
            return Retcode.CHALLENGE_NOT_EXIST;
        }
        // onLeave() deactivates the run. Do not discard a valid attempt when exit was rejected.
        player.setInstance(null);
        player.save(); notifyGroup(groupId); return Retcode.SUCC;
    }

    synchronized void saveRun() { player.save(); }
    synchronized void leaveInstance(ChallengePeakProgress.Run run) { if (progress.run == run) { run.active = false; player.save(); } }

    synchronized void settle(ChallengePeakProgress.Run run, boolean win, List<Integer> targets) {
        boolean unlockedBefore = easyUnlocked(run.groupId);
        run.targets = new ArrayList<>(targets);
        if (win) {
            var record = progress.record(run.levelId, run.hard, true);
            record.lineup = new ArrayList<>(run.lineup); record.lastBuff = run.buffId;
            if (betterRecord(record, run, targets.size())) {
                record.hasRecord = true; record.rounds = run.rounds; record.roundsKnown = run.roundsKnown; record.targets = new ArrayList<>(targets);
                record.recordLineup = new ArrayList<>(run.lineup); record.recordBuff = run.buffId;
            }
        }
        var response = ChallengePeakSettleScNotify.newInstance().setIsWin(win).setPeakId(run.levelId);
        if (run.roundsKnown) response.setCyclesUsed(run.rounds);
        if (win && !ChallengePeakGameData.isBoss(run.levelId)) response.setIsUnlockEasyBoss(!unlockedBefore && easyUnlocked(run.groupId));
        if (win && ChallengePeakGameData.isBoss(run.levelId) && run.hard) response.setHardModeHasPassed(true);
        else {
            for (int id : targets) response.addFinishedTargetList(id);
            if (win && ChallengePeakGameData.isBoss(run.levelId)) {
                boolean color = run.roundsKnown && run.rounds == 0;
                response.setHardModeHasPassed(color).setIsBossTargetBetter(color);
                if (run.roundsKnown) response.setTurnLeft(Math.max(0, turnBudget(run.levelId, false) - run.rounds));
            }
        }
        player.save();
        send(ChallengePeakOpcodes.ChallengePeakSettleScNotify, response);
        if (win && ChallengePeakGameData.isBoss(run.levelId)) grantMedal(run.groupId, run.levelId);
        notifyGroup(run.groupId);
    }

    public synchronized ChallengePeakGroup groupInfo(int groupId) {
        var group = ChallengePeakGameData.group(groupId);
        var response = ChallengePeakGroup.newInstance().setPeakGroupId(groupId).setDisableHardMode(easyUnlocked(groupId) && !hard(groupId));
        if (group == null) return response;
        int clears = 0;
        var best = ChallengePeakBestRecordList.newInstance();
        for (int levelId : group.PreLevelIDList) {
            var record = progress.record(levelId, false, false);
            var row = ChallengePeak.newInstance().setPeakId(levelId).setHasPassed(record != null && record.hasRecord);
            if (record != null) {
                for (int id : record.lineup) row.addPeakAvatarIdList(id);
                if (record.hasRecord) {
                    clears++; if (record.roundsKnown) row.setCyclesUsed(record.rounds);
                    for (int id : record.targets) row.addFinishedTargetList(id);
                    var bestRow = ChallengePeakBestRecord.newInstance().setPeakId(levelId);
                    if (record.roundsKnown) bestRow.setCyclesUsed(record.rounds);
                    for (int id : record.targets) bestRow.addFinishedTargetList(id);
                    for (int id : record.recordLineup) bestRow.addPeakAvatarIdList(recordAvatar(id));
                    best.addPeaks(bestRow);
                }
            }
            response.addPeaks(row);
        }
        if (best.getPeaks().length() > 0) response.setBestRecordList(best);
        response.setCountOfPeaks(group.PreLevelIDList.length).setObtainedStars(clears);
        for (int id : progress.group(groupId).claimedRewards) response.addTakenStarRewards(id);
        var easy = progress.record(group.BossLevelID, false, false); var hard = progress.record(group.BossLevelID, true, false);
        var boss = ChallengePeakBoss.newInstance().setEasyMode(clearance(group.BossLevelID, false, easy, easy == null ? hard : easy))
                .setHardMode(clearance(group.BossLevelID, true, hard, hard == null ? easy : hard)).setHardModeHasPassed(color(easy, hard));
        if (easy != null && easy.hasRecord) for (int id : easy.targets) boss.addFinishedTargetList(id);
        response.setPeakBoss(boss);
        return response;
    }

    private ChallengePeakRecordAvatar recordAvatar(int id) {
        var avatar = player.getAvatarById(id);
        return ChallengePeakRecordAvatar.newInstance().setAvatarId(id).setSkinId(avatar == null ? 0 : avatar.getData().getSkinId());
    }

    private ChallengePeakBossClearance clearance(int level, boolean hard, ChallengePeakProgress.Record record, ChallengePeakProgress.Record last) {
        var response = ChallengePeakBossClearance.newInstance().setHasPassed(record != null && record.hasRecord);
        if (last != null) {
            for (int id : last.lineup) response.addPeakAvatarIdList(id);
            response.setBuffId(last.lastBuff);
        }
        if (record == null) return response;
        if (record.hasRecord) {
            response.setBestRecordBuffId(record.recordBuff);
            if (record.roundsKnown) response.setBestCycleCount(record.rounds).setMaxLeftTurn(Math.max(0, turnBudget(level, hard) - record.rounds));
            for (int id : record.recordLineup) response.addBestRecordAvatarList(recordAvatar(id));
        }
        return response;
    }

    static int turnBudget(int levelId, boolean hard) {
        var boss = ChallengePeakGameData.boss(levelId); var level = ChallengePeakGameData.level(levelId);
        if (hard && boss != null) { var target = ChallengePeakGameData.target(boss.HardTarget); return target == null ? 0 : target.TargetParam; }
        return level == null ? 0 : Arrays.stream(level.NormalTargetList).mapToObj(ChallengePeakGameData::target).filter(java.util.Objects::nonNull).mapToInt(target -> target.TargetParam).max().orElse(0);
    }

    static boolean color(ChallengePeakProgress.Record easy, ChallengePeakProgress.Record hard) { return hard != null && hard.hasRecord || easy != null && easy.hasRecord && easy.roundsKnown && easy.rounds == 0; }

    static boolean betterRecord(ChallengePeakProgress.Record old, ChallengePeakProgress.Run run, int targetCount) {
        if (!old.hasRecord) return true;
        if (targetCount != old.targets.size()) return targetCount > old.targets.size();
        if (run.roundsKnown != old.roundsKnown) return run.roundsKnown;
        return run.roundsKnown && run.rounds < old.rounds;
    }

    public synchronized TakeChallengePeakRewardScRsp takeRewards(int groupId, Iterable<Integer> requestedIds) {
        var response = TakeChallengePeakRewardScRsp.newInstance().setPeakGroupId(groupId);
        var group = ChallengePeakGameData.group(groupId);
        if (group == null) return response.setRetcode(1);
        HashSet<Integer> requested = new HashSet<>(); for (int id : requestedIds) requested.add(id);
        var rewardRows = ChallengePeakGameData.rewards(group.RewardGroupID);
        for (int id : requested) if (rewardRows.stream().noneMatch(row -> row.ID == id)) return response.setRetcode(1);
        int clears = 0, stars = 0;
        for (int id : group.PreLevelIDList) { var record = progress.record(id, false, false); if (record != null && record.hasRecord) { clears++; stars += record.targets.size(); } }
        var boss = progress.record(group.BossLevelID, false, false); int bossStars = boss != null && boss.hasRecord ? boss.targets.size() : 0;
        var claimed = progress.group(groupId).claimedRewards;
        var eligible = new ArrayList<ChallengePeakGameData.Reward>();
        for (var row : rewardRows) {
            if (!requested.isEmpty() && !requested.contains(row.ID) || claimed.contains(row.ID)) continue;
            boolean earned = switch (row.RewardType) { case "MOB_PASS_REWARD" -> clears >= row.TypeValue; case "MOB_STAR_REWARD" -> stars >= row.TypeValue; case "BOSS_STAR_REWARD" -> bossStars >= row.TypeValue; default -> false; };
            if (!earned) { if (!requested.isEmpty()) return response.setRetcode(1); continue; }
            var reward = GameData.getRewardExcelMap().get(row.RewardID);
            if (reward == null || reward.getRewards().isEmpty()) return response.setRetcode(1);
            for (var entry : reward.getRewards().int2IntEntrySet()) if (!GameData.getItemExcelMap().containsKey(entry.getIntKey())) return response.setRetcode(1);
            eligible.add(row);
        }
        for (var row : eligible) {
            var reward = GameData.getRewardExcelMap().get(row.RewardID);
            // Inventory converts max-level EXP into credits by mutating its argument; never pass shared resource state.
            var grant = new ItemParamMap(); grant.add(reward.getRewards());
            var granted = player.getInventory().addItems(grant);
            var result = ChallengePeakRewardGroup.newInstance().setRewardId(row.ID);
            for (var item : granted) result.getMutableReward().addItemList(Item.newInstance().setItemId(item.getItemId()).setNum(item.getCount()));
            claimed.add(row.ID); response.addPeakRewardGroupList(result); player.save();
        }
        return response;
    }

    private void grantMedal(int groupId, int levelId) {
        var easy = progress.record(levelId, false, false); var hard = progress.record(levelId, true, false);
        int rank = color(easy, hard) ? 4 : easy != null && easy.hasRecord ? Math.min(3, easy.targets.size()) : 0;
        var saved = progress.group(groupId);
        if (rank <= saved.grantedMedalRank) return;
        var group = ChallengePeakGameData.group(groupId);
        for (var row : ChallengePeakGameData.rewards(group.RewardGroupID)) {
            boolean matches = rank == 4 ? "BOSS_COLOR_TARGET_REWARD".equals(row.RewardType)
                    : "BOSS_STAR_LIMIT_REWARD".equals(row.RewardType) && row.TypeValue == rank;
            if (!matches) continue;
            var reward = GameData.getRewardExcelMap().get(row.RewardID);
            if (reward == null || reward.getRewards().isEmpty()) return;
            for (var entry : reward.getRewards().int2IntEntrySet()) if (!GameData.getItemExcelMap().containsKey(entry.getIntKey())) return;
            var grant = new ItemParamMap(); grant.add(reward.getRewards());
            player.getInventory().addItems(grant); saved.grantedMedalRank = rank; player.save(); return;
        }
    }

    void notifyGroup(int groupId) { send(ChallengePeakOpcodes.ChallengePeakGroupDataUpdateScNotify, ChallengePeakGroupDataUpdateScNotify.newInstance().setChallengePeakGroup(groupInfo(groupId))); }
    private void send(int opcode, ProtoMessage<?> data) { var packet = new BasePacket(opcode); packet.setData(data); player.sendPacket(packet); }
}
