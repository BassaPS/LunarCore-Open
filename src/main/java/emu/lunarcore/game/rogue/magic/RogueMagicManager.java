package emu.lunarcore.game.rogue.magic;

import java.util.*;

import emu.lunarcore.data.GameData;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.player.BasePlayerManager;
import emu.lunarcore.game.player.Player;

/**
 * Core manager for Simulated Universe: Unknowable Domain (RogueMagic).
 * Handles run lifecycle, scepter/component dressing & synthesis, talent unlocks,
 * avatar revival, and settlement rewards with strict validation and zero item/unit loss.
 */
public final class RogueMagicManager extends BasePlayerManager {
    private static final int TALENT_POINT_ITEM_ID = 281026;
    private static final int MAX_SCEPTERS = 3;
    private static final int MAX_BAG_UNITS = 64;

    public record SettleResult(
            int retcode,
            List<GameItem> rewards,
            List<RogueMagicProgress.ScepterState> finalScepters,
            List<RogueMagicProgress.UnitState> finalUnits,
            int clearedAreaId) {}

    private final RogueMagicProgress progress;

    public RogueMagicManager(Player player, RogueMagicProgress progress) {
        super(player);
        this.progress = progress;
        this.progress.normalize();
    }

    public synchronized RogueMagicProgress getProgress() {
        progress.normalize();
        return progress;
    }

    public synchronized int startRun(int areaId, int branchId, List<Integer> baseAvatars, List<Integer> trialAvatars) {
        progress.normalize();
        var data = RogueMagicGameData.get();
        var area = data.areas().get(areaId);
        if (area == null) return 1;
        if (progress.getRun() != null) return 1; // Must settle existing run before starting another

        List<Integer> resolvedBase = new ArrayList<>();
        if (baseAvatars != null) {
            for (int aid : baseAvatars) {
                if (aid > 0 && !resolvedBase.contains(aid)) resolvedBase.add(aid);
            }
        }
        List<Integer> resolvedTrial = new ArrayList<>();
        if (trialAvatars != null) {
            for (int tid : trialAvatars) {
                if (tid > 0 && !resolvedTrial.contains(tid)) resolvedTrial.add(tid);
            }
        }
        if (resolvedBase.isEmpty() && resolvedTrial.isEmpty()) {
            resolvedBase.addAll(getPlayer().getCurrentLineup().getAvatars());
        }
        if (resolvedBase.isEmpty() && resolvedTrial.isEmpty()) return 1;

        var run = new RogueMagicProgress.ActiveRun();
        run.setAreaId(areaId);
        run.setBranchId(branchId);
        run.setLayerIds(new ArrayList<>(area.layerIds()));
        run.setCurLayerIndex(0);
        int firstLayer = area.layerIds().get(0);
        run.setCurLayerId(firstLayer);
        int firstRoom = firstLayer * 10 + 1;
        run.setCurRoomId(firstRoom);
        run.getVisitedRoomIds().add(firstRoom);
        run.setLineupAvatarIds(resolvedBase);
        run.setTrialAvatarIds(resolvedTrial);
        run.setCoin(200);

        // Starter scepter + starter component units from primary tables
        var starterScepter = new RogueMagicProgress.ScepterState();
        starterScepter.setScepterId(data.defaultStarterScepterId());
        starterScepter.setLevel(1);
        run.getScepters().add(starterScepter);

        for (int uid : data.defaultStarterUnitIds()) {
            var u = new RogueMagicProgress.UnitState();
            u.setUnitId(uid);
            u.setLevel(1);
            run.getBagUnits().add(u);
        }

        progress.setRun(run);
        getPlayer().save();
        return 0;
    }

    public synchronized int enterRun() {
        progress.normalize();
        return progress.getRun() != null ? 0 : 1;
    }

    public synchronized int enterLayer(int curRoomId, int nextLayerId) {
        progress.normalize();
        var run = progress.getRun();
        if (run == null) return 1;
        int idx = run.getLayerIds().indexOf(nextLayerId);
        if (idx < 0) return 1;
        run.setCurLayerIndex(idx);
        run.setCurLayerId(nextLayerId);
        int nextRoom = nextLayerId * 10 + 1;
        run.setCurRoomId(nextRoom);
        if (!run.getVisitedRoomIds().contains(nextRoom)) {
            run.getVisitedRoomIds().add(nextRoom);
        }
        getPlayer().save();
        return 0;
    }

    public synchronized int enterRoom(int curRoomId, int nextRoomId) {
        progress.normalize();
        var run = progress.getRun();
        if (run == null || nextRoomId <= 0) return 1;
        run.setCurRoomId(nextRoomId);
        if (!run.getVisitedRoomIds().contains(nextRoomId)) {
            run.getVisitedRoomIds().add(nextRoomId);
            run.setCoin(Math.addExact(run.getCoin(), 50));
            if (run.getBagUnits().size() < MAX_BAG_UNITS) {
                var starters = RogueMagicGameData.get().defaultStarterUnitIds();
                if (!starters.isEmpty()) {
                    var u = new RogueMagicProgress.UnitState();
                    u.setUnitId(starters.get(run.getVisitedRoomIds().size() % starters.size()));
                    u.setLevel(1);
                    run.getBagUnits().add(u);
                }
            }
        }
        getPlayer().save();
        return 0;
    }

    public synchronized int leaveRun() {
        progress.normalize();
        // Leave pauses the run without deleting it (matching official SU behavior)
        return progress.getRun() != null ? 0 : 1;
    }

    public synchronized SettleResult settleRun() {
        progress.normalize();
        var run = progress.getRun();
        if (run == null) {
            return new SettleResult(1, List.of(), List.of(), List.of(), 0);
        }
        int areaId = run.getAreaId();
        List<RogueMagicProgress.ScepterState> scepters = new ArrayList<>(run.getScepters());
        List<RogueMagicProgress.UnitState> units = new ArrayList<>(run.getBagUnits());
        List<GameItem> rewards = new ArrayList<>();

        var area = RogueMagicGameData.get().areas().get(areaId);
        if (area != null && progress.getClearedAreaIds().add(areaId) && area.firstRewardId() > 0) {
            var rewardExcel = GameData.getRewardExcelMap().get(area.firstRewardId());
            if (rewardExcel != null && rewardExcel.getRewards() != null) {
                rewards.addAll(getPlayer().getInventory().addItems(rewardExcel.getRewards(), true));
            }
        }
        // Grant talent points (281026 is ItemMainType=Virtual, persisted on RogueMagicProgress)
        int pts = Math.max(25, run.getVisitedRoomIds().size() * 15);
        progress.setTalentPoints(Math.addExact(progress.getTalentPoints(), pts));
        var talentItem = GameData.getItemExcelMap().get(TALENT_POINT_ITEM_ID);
        if (talentItem != null) {
            rewards.add(new GameItem(talentItem, pts));
        }

        progress.setTotalClearedRuns(progress.getTotalClearedRuns() + 1);
        progress.setRun(null);
        getPlayer().save();
        return new SettleResult(0, rewards, scepters, units, areaId);
    }

    public synchronized int enableTalent(int talentId) {
        progress.normalize();
        var talent = RogueMagicGameData.get().talents().get(talentId);
        if (talent == null) return 1;
        if (progress.getEnabledTalentIds().contains(talentId)) return 1;
        int virtualCost = 0;
        List<emu.lunarcore.data.common.ItemParam> invCosts = new ArrayList<>();
        for (var cost : talent.costs()) {
            if (cost.getId() == TALENT_POINT_ITEM_ID) {
                virtualCost = Math.addExact(virtualCost, cost.getCount());
            } else {
                invCosts.add(cost);
            }
        }
        if (progress.getTalentPoints() < virtualCost) return 1;
        if (!invCosts.isEmpty() && !getPlayer().getInventory().hasItems(invCosts)) return 1;
        if (virtualCost > 0) progress.setTalentPoints(progress.getTalentPoints() - virtualCost);
        if (!invCosts.isEmpty()) getPlayer().getInventory().removeItemsByParams(invCosts);
        progress.getEnabledTalentIds().add(talentId);
        getPlayer().save();
        return 0;
    }

    public synchronized int dressInUnit(int scepterId, int unitId, int slotId) {
        progress.normalize();
        var run = progress.getRun();
        if (run == null || scepterId <= 0 || unitId <= 0 || slotId < 0) return 1;

        RogueMagicProgress.ScepterState targetScepter = findScepter(run, scepterId);
        if (targetScepter == null) return 1;

        var scepterExcel = RogueMagicGameData.get().getScepter(targetScepter.getScepterId(), targetScepter.getLevel());
        int maxSlots = scepterExcel != null ? scepterExcel.maxSlots() : 4;
        if (slotId >= maxSlots) return 1;

        // Verify unit exists in bag
        RogueMagicProgress.UnitState bagUnit = removeOneBagUnit(run, unitId);
        if (bagUnit == null) return 1;

        // If slot already occupied, safely return previous unit to bag (zero loss!)
        Integer previousUnitId = targetScepter.getSlotUnitIds().put(slotId, unitId);
        if (previousUnitId != null && previousUnitId > 0) {
            var returned = new RogueMagicProgress.UnitState();
            returned.setUnitId(previousUnitId);
            returned.setLevel(1);
            run.getBagUnits().add(returned);
        }
        getPlayer().save();
        return 0;
    }

    public synchronized int takeOffUnits(int scepterId, List<Integer> unitIds) {
        progress.normalize();
        var run = progress.getRun();
        if (run == null || scepterId <= 0) return 1;
        var targetScepter = findScepter(run, scepterId);
        if (targetScepter == null) return 1;

        boolean removedAny = false;
        var it = targetScepter.getSlotUnitIds().entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            if (unitIds == null || unitIds.isEmpty() || unitIds.contains(entry.getValue())) {
                var returned = new RogueMagicProgress.UnitState();
                returned.setUnitId(entry.getValue());
                returned.setLevel(1);
                run.getBagUnits().add(returned);
                it.remove();
                removedAny = true;
            }
        }
        if (!removedAny) return 1;
        getPlayer().save();
        return 0;
    }

    public synchronized int autoDressInUnits(List<Integer> preferredUnitIds) {
        progress.normalize();
        var run = progress.getRun();
        if (run == null || run.getScepters().isEmpty()) return 1;

        List<Integer> candidates = new ArrayList<>();
        if (preferredUnitIds != null && !preferredUnitIds.isEmpty()) {
            candidates.addAll(preferredUnitIds);
        } else {
            for (var u : run.getBagUnits()) candidates.add(u.getUnitId());
        }

        for (var scepter : run.getScepters()) {
            var excel = RogueMagicGameData.get().getScepter(scepter.getScepterId(), scepter.getLevel());
            int maxSlots = excel != null ? excel.maxSlots() : 4;
            for (int slot = 0; slot < maxSlots && !candidates.isEmpty(); slot++) {
                if (scepter.getSlotUnitIds().containsKey(slot)) continue;
                int uid = candidates.remove(0);
                if (removeOneBagUnit(run, uid) != null) {
                    scepter.getSlotUnitIds().put(slot, uid);
                }
            }
        }
        getPlayer().save();
        return 0;
    }

    public synchronized boolean setAutoDressInUnit(boolean enabled) {
        progress.normalize();
        progress.setAutoDressInUnit(enabled);
        getPlayer().save();
        return enabled;
    }

    public synchronized int composeUnits(List<Integer> unitIds) {
        progress.normalize();
        var run = progress.getRun();
        if (run == null || unitIds == null || unitIds.size() < 3) return 1;

        // Atomic verification: confirm all 3 requested unit instances exist in bag BEFORE mutating
        Map<Integer, Integer> requiredCounts = new LinkedHashMap<>();
        for (int i = 0; i < 3; i++) {
            int uid = unitIds.get(i);
            if (uid <= 0) return 1;
            requiredCounts.merge(uid, 1, Integer::sum);
        }
        Map<Integer, Integer> availableCounts = new HashMap<>();
        int maxInputLevel = 1;
        for (var u : run.getBagUnits()) {
            availableCounts.merge(u.getUnitId(), 1, Integer::sum);
            if (requiredCounts.containsKey(u.getUnitId())) {
                maxInputLevel = Math.max(maxInputLevel, u.getLevel());
            }
        }
        for (var req : requiredCounts.entrySet()) {
            if (availableCounts.getOrDefault(req.getKey(), 0) < req.getValue()) {
                return 1;
            }
        }

        // Remove the 3 consumed units and synthesize 1 upgraded unit
        int firstId = unitIds.get(0);
        for (int i = 0; i < 3; i++) {
            removeOneBagUnit(run, unitIds.get(i));
        }
        var composed = new RogueMagicProgress.UnitState();
        composed.setUnitId(firstId);
        composed.setLevel(Math.min(3, maxInputLevel + 1));
        run.getBagUnits().add(composed);
        getPlayer().save();
        return 0;
    }

    public synchronized int reviveAvatars(List<Integer> avatarIds) {
        progress.normalize();
        var run = progress.getRun();
        if (run == null || avatarIds == null || avatarIds.isEmpty()) return 1;
        // Restore HP in current lineup safely
        var lineup = getPlayer().getCurrentLineup();
        if (lineup != null) {
            lineup.heal(10000, true);
        }
        if (run.getCoin() >= 100) {
            run.setCoin(run.getCoin() - 100);
        }
        getPlayer().save();
        return 0;
    }

    private static RogueMagicProgress.ScepterState findScepter(RogueMagicProgress.ActiveRun run, int scepterId) {
        for (var s : run.getScepters()) {
            if (s.getScepterId() == scepterId) return s;
        }
        return null;
    }

    private static RogueMagicProgress.UnitState removeOneBagUnit(RogueMagicProgress.ActiveRun run, int unitId) {
        var it = run.getBagUnits().iterator();
        while (it.hasNext()) {
            var u = it.next();
            if (u.getUnitId() == unitId) {
                it.remove();
                return u;
            }
        }
        return null;
    }
}
