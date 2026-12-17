package emu.lunarcore.game.misc;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import emu.lunarcore.GameConstants;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.player.BasePlayerManager;
import emu.lunarcore.game.player.Player;

/**
 * Manages Archive favourites, Assignments (time-accumulation up to 30h), SMS Messages,
 * Phone Case, Daily Pom-Pom, Relic Filter Plans, and Batch Light Cone Superimposition.
 */
public class MiscSystemsManager extends BasePlayerManager {
    private static final int MAX_EXPEDITION_SLOTS = 4;
    private static final int MAX_ACCUMULATION_HOURS = 30;

    private final MiscSystemsProgress progress;

    public MiscSystemsManager(Player player, MiscSystemsProgress progress) {
        super(player);
        this.progress = progress;
        this.progress.normalize();
    }

    public MiscSystemsProgress getProgress() {
        progress.normalize();
        return progress;
    }

    // ---- Archive Favourites ----

    public synchronized boolean favourArchive(int itemId, boolean fav) {
        progress.normalize();
        if (itemId <= 0) return false;
        if (fav) progress.getFavouriteArchiveIds().add(itemId);
        else progress.getFavouriteArchiveIds().remove(itemId);
        getPlayer().save();
        return true;
    }

    // ---- Assignments / Expeditions (Chapter 9 §3: Time-Accumulation, max 4 slots, 30h cap) ----

    public record ExpeditionClaimResult(List<Integer> expeditionIds, List<List<GameItem>> rewardsPerSlot, long newStartTime) {}

    public synchronized ExpeditionClaimResult acceptMultipleExpeditions(List<Integer> requestedIds) {
        progress.normalize();
        // Auto-claim any accumulated rewards from previously active assignments
        List<List<GameItem>> autoRewards = new ArrayList<>();
        if (!progress.getActiveExpeditionIds().isEmpty() && progress.getExpeditionStartEpochSec() > 0) {
            long elapsedSec = Math.max(0L, Instant.now().getEpochSecond() - progress.getExpeditionStartEpochSec());
            if (elapsedSec >= 3600) {
                autoRewards = claimCurrentRewardsInternal((int) Math.min(MAX_ACCUMULATION_HOURS, elapsedSec / 3600));
            }
        }

        Set<Integer> valid = new LinkedHashSet<>();
        var all = ExpeditionGameData.getAll();
        for (int id : requestedIds) {
            if (valid.size() >= MAX_EXPEDITION_SLOTS) break;
            if (all.isEmpty() || all.containsKey(id)) valid.add(id);
        }
        progress.setActiveExpeditionIds(new ArrayList<>(valid));
        long now = Instant.now().getEpochSecond();
        progress.setExpeditionStartEpochSec(now);
        getPlayer().save();
        return new ExpeditionClaimResult(List.copyOf(progress.getActiveExpeditionIds()), autoRewards, now);
    }

    public synchronized ExpeditionClaimResult takeMultipleExpeditionRewards() {
        progress.normalize();
        if (progress.getActiveExpeditionIds().isEmpty()) {
            return new ExpeditionClaimResult(List.of(), List.of(), progress.getExpeditionStartEpochSec());
        }
        long now = Instant.now().getEpochSecond();
        long elapsedSec = Math.max(0L, now - progress.getExpeditionStartEpochSec());
        // Spec §3.1: 1h per tick up to 30h max (minimum 1h tick on explicit claim for smooth playtest)
        int hours = (int) Math.max(1L, Math.min(MAX_ACCUMULATION_HOURS, elapsedSec / 3600));
        List<List<GameItem>> perSlot = claimCurrentRewardsInternal(hours);
        progress.setExpeditionStartEpochSec(now);
        getPlayer().save();
        return new ExpeditionClaimResult(List.copyOf(progress.getActiveExpeditionIds()), perSlot, now);
    }

    private List<List<GameItem>> claimCurrentRewardsInternal(int hours) {
        List<List<GameItem>> perSlot = new ArrayList<>();
        List<GameItem> toGrant = new ArrayList<>();
        for (int eid : progress.getActiveExpeditionIds()) {
            var entry = ExpeditionGameData.get(eid);
            int itemId = entry != null ? entry.rewardItemId() : GameConstants.MATERIAL_COIN_ID;
            int count = (entry != null ? entry.perHourCount() : 1000) * hours;
            var excel = GameData.getItemExcelMap().get(itemId);
            List<GameItem> slotItems = new ArrayList<>();
            if (excel != null && count > 0) {
                var gi = new GameItem(excel, count);
                slotItems.add(gi);
                toGrant.add(gi);
            }
            perSlot.add(slotItems);
        }
        if (!toGrant.isEmpty()) getPlayer().getInventory().addItems(toGrant);
        return perSlot;
    }

    // ---- SMS Messages (Chapter 9 §5.1) ----

    public synchronized List<GameItem> finishMessageSection(int sectionId) {
        progress.normalize();
        List<GameItem> rewards = new ArrayList<>();
        if (sectionId > 0 && progress.getFinishedMessageSectionIds().add(sectionId)) {
            var jade = GameData.getItemExcelMap().get(GameConstants.MATERIAL_HCOIN_ID);
            if (jade != null) {
                var gi = new GameItem(jade, 5);
                rewards.add(gi);
                getPlayer().getInventory().addItems(rewards);
            }
            getPlayer().save();
        }
        return rewards;
    }

    public synchronized void finishMessageItem(int itemId) {
        progress.normalize();
        if (itemId > 0 && progress.getFinishedMessageItemIds().add(itemId)) {
            getPlayer().save();
        }
    }

    public synchronized void finishPerformSection(int sectionId) {
        progress.normalize();
        if (sectionId > 0 && progress.getFinishedPerformSectionIds().add(sectionId)) {
            getPlayer().save();
        }
    }

    // ---- Phone Case & Daily Pom-Pom ----

    public synchronized int selectPhoneCase(int caseId) {
        progress.normalize();
        int prev = progress.getSelectedPhoneCase();
        progress.setSelectedPhoneCase(caseId);
        getPlayer().setPhoneCase(caseId);
        getPlayer().save();
        return prev;
    }

    public synchronized void dailyFirstMeetPam() {
        progress.normalize();
        String today = LocalDate.now(ZoneOffset.UTC).toString();
        if (!today.equals(progress.getLastPamMeetDay())) {
            progress.setLastPamMeetDay(today);
            getPlayer().save();
        }
    }

    // ---- Relic Filter Plans ----

    public synchronized MiscSystemsProgress.RelicFilterPlan addRelicFilterPlan(
            String name, boolean marked, int avatarId, byte[] iconBytes, byte[] settingsBytes) {
        progress.normalize();
        int nextSlot = 1;
        while (progress.getRelicFilterPlans().containsKey(nextSlot)) nextSlot++;
        var plan = new MiscSystemsProgress.RelicFilterPlan();
        plan.setSlotIndex(nextSlot);
        plan.setName(name != null ? name : "");
        plan.setMarked(marked);
        plan.setAvatarId(avatarId);
        plan.setUpdateTime(Instant.now().getEpochSecond());
        plan.setIconBytes(iconBytes);
        plan.setSettingsBytes(settingsBytes);
        progress.getRelicFilterPlans().put(nextSlot, plan);
        getPlayer().save();
        return plan;
    }

    public synchronized MiscSystemsProgress.RelicFilterPlan modifyRelicFilterPlan(
            int slotIndex, String name, byte[] iconBytes, byte[] settingsBytes) {
        progress.normalize();
        var plan = progress.getRelicFilterPlans().get(slotIndex);
        if (plan == null) return null;
        if (name != null) plan.setName(name);
        if (iconBytes != null) plan.setIconBytes(iconBytes);
        if (settingsBytes != null) plan.setSettingsBytes(settingsBytes);
        plan.setUpdateTime(Instant.now().getEpochSecond());
        getPlayer().save();
        return plan;
    }

    public synchronized void deleteRelicFilterPlans(boolean deleteAll, List<Integer> slots) {
        progress.normalize();
        if (deleteAll) progress.getRelicFilterPlans().clear();
        else if (slots != null) slots.forEach(progress.getRelicFilterPlans()::remove);
        getPlayer().save();
    }

    public synchronized void markRelicFilterPlans(boolean markAll, boolean marked, List<Integer> slots) {
        progress.normalize();
        if (markAll) {
            progress.getRelicFilterPlans().values().forEach(p -> p.setMarked(marked));
        } else if (slots != null) {
            for (int s : slots) {
                var p = progress.getRelicFilterPlans().get(s);
                if (p != null) p.setMarked(marked);
            }
        }
        getPlayer().save();
    }

    // ---- Batch Light Cone Superimposition ----

    public synchronized int batchRankUpEquipment(List<NativeMisc4752.BatchRankUpEntry> entries) {
        if (entries == null || entries.isEmpty()) return 0;
        var inv = getPlayer().getInventory();
        for (var entry : entries) {
            GameItem target = inv.getItemByUid(entry.targetUid());
            if (target == null || target.getExcel() == null || !target.getExcel().isEquipment()) continue;
            int rankGain = 0;
            for (int costUid : entry.costEquipmentUids()) {
                if (costUid == entry.targetUid()) continue;
                GameItem fodder = inv.getItemByUid(costUid);
                if (fodder == null || fodder.getExcel() == null || !fodder.getExcel().isEquipment() || fodder.isLocked() || fodder.getEquipAvatar() != null) continue;
                if (fodder.getItemId() != target.getItemId()) continue;
                if (target.getRank() + rankGain >= 5) break;
                int add = Math.max(1, fodder.getRank());
                rankGain += add;
                inv.removeItem(fodder, 1);
            }
            if (rankGain > 0) {
                target.setRank(Math.min(5, target.getRank() + rankGain));
                target.save();
            }
        }
        getPlayer().save();
        return 0;
    }

    // =========================================================================
    // Priority S (v69): Level Rewards, Stamina Exchange, Growth Target,
    // Relic Preset, Relic SmartWear, Offering, CityShop, HeartDial, MapRotation
    // =========================================================================

    private static final int[] STAMINA_EXCHANGE_COSTS = {50, 75, 75, 100, 100, 150, 150, 200};
    private static final int STAMINA_EXCHANGE_AMOUNT = 60;
    private static final int MAX_RELIC_PRESET_PLANS = 100;
    private static final int MAX_SMART_WEAR_PLANS = 100;

    // ---- Trailblaze Level Rewards ----

    public record LevelRewardResult(int retcode, int level, List<GameItem> rewards) {}

    public synchronized List<Integer> getTakenPlayerLevelRewards() {
        progress.normalize();
        List<Integer> out = new ArrayList<>(progress.getTakenPlayerLevelRewards());
        out.sort(Integer::compareTo);
        return out;
    }

    public synchronized LevelRewardResult takePlayerLevelReward(int level) {
        progress.normalize();
        if (level < 1 || level > getPlayer().getLevel()) {
            return new LevelRewardResult(1, level, List.of());
        }
        var excel = GameData.getPlayerLevelExcelMap().get(level);
        if (excel == null || excel.getEffectiveRewardId() <= 0) {
            return new LevelRewardResult(1, level, List.of());
        }
        if (progress.getTakenPlayerLevelRewards().contains(level)) {
            return new LevelRewardResult(1, level, List.of());
        }
        List<GameItem> granted = List.of();
        var rewardExcel = GameData.getRewardExcelMap().get(excel.getEffectiveRewardId());
        if (rewardExcel != null && rewardExcel.getRewards() != null) {
            granted = getPlayer().getInventory().addItems(rewardExcel.getRewards(), true);
        }
        progress.getTakenPlayerLevelRewards().add(level);
        getPlayer().save();
        return new LevelRewardResult(0, level, granted);
    }

    // ---- Stamina Exchange (Stellar Jade -> 60 Trailblaze Power, max 8/day) ----

    public record StaminaExchangeResult(int retcode, int costJade, int staminaAdded, int exchangeTimes, long lastRecoverTime) {}

    public synchronized StaminaExchangeResult exchangeStamina() {
        progress.normalize();
        String today = LocalDate.now(ZoneOffset.UTC).toString();
        if (!today.equals(progress.getStaminaExchangeDay())) {
            progress.setStaminaExchangeDay(today);
            progress.setStaminaExchangeTimes(0);
        }
        int used = progress.getStaminaExchangeTimes();
        if (used < 0 || used >= STAMINA_EXCHANGE_COSTS.length) {
            return new StaminaExchangeResult(1, 0, 0, used, getPlayer().getNextStaminaRecover() / 1000L);
        }
        int cost = STAMINA_EXCHANGE_COSTS[used];
        if (getPlayer().getHcoin() < cost) {
            return new StaminaExchangeResult(1, 0, 0, used, getPlayer().getNextStaminaRecover() / 1000L);
        }
        getPlayer().addHCoin(-cost);
        getPlayer().addStamina(STAMINA_EXCHANGE_AMOUNT);
        progress.setStaminaExchangeTimes(used + 1);
        getPlayer().save();
        return new StaminaExchangeResult(0, cost, STAMINA_EXCHANGE_AMOUNT, progress.getStaminaExchangeTimes(),
                getPlayer().getNextStaminaRecover() / 1000L);
    }

    // ---- Growth Target Avatar ----

    public record GrowthTargetResult(int retcode, int avatarId, int targetType, List<Integer> targetList) {}

    public synchronized GrowthTargetResult setGrowthTarget(int avatarId, int targetType, List<Integer> targetList) {
        progress.normalize();
        if (avatarId < 0) return new GrowthTargetResult(1, 0, 0, List.of());
        if (avatarId > 0 && getPlayer().getAvatarById(avatarId) == null && GameData.getAvatarExcelMap().get(avatarId) == null) {
            return new GrowthTargetResult(1, avatarId, targetType, List.of());
        }
        List<Integer> cleaned = new ArrayList<>();
        if (targetList != null) {
            for (int v : targetList) {
                if (v >= 0 && !cleaned.contains(v)) cleaned.add(v);
            }
        }
        progress.setGrowthTargetAvatarId(avatarId);
        progress.setGrowthTargetType(targetType);
        progress.setGrowthTargetList(cleaned);
        getPlayer().save();
        return new GrowthTargetResult(0, avatarId, targetType, List.copyOf(cleaned));
    }

    // ---- Relic Preset Plans ----

    public synchronized List<MiscSystemsProgress.RelicPresetPlan> getRelicPresetPlans(int avatarId) {
        progress.normalize();
        List<MiscSystemsProgress.RelicPresetPlan> out = new ArrayList<>();
        for (var p : progress.getRelicPresetPlans().values()) {
            if (avatarId <= 0 || p.getAvatarId() == avatarId) {
                out.add(p);
            }
        }
        return out;
    }

    public synchronized MiscSystemsProgress.RelicPresetPlan addRelicPresetPlan(
            int avatarId, String name, int sourceType, int iconType, List<Integer> relicUids) {
        progress.normalize();
        if (avatarId <= 0 || progress.getRelicPresetPlans().size() >= MAX_RELIC_PRESET_PLANS) {
            return null;
        }
        int nextId = 1;
        while (progress.getRelicPresetPlans().containsKey(nextId)) nextId++;
        var plan = new MiscSystemsProgress.RelicPresetPlan();
        plan.setPlanId(nextId);
        plan.setAvatarId(avatarId);
        plan.setName(name != null ? name.trim() : "");
        plan.setSourceType(sourceType);
        plan.setIconType(iconType);
        plan.setRelicUids(sanitizeUniquePositive(relicUids));
        progress.getRelicPresetPlans().put(nextId, plan);
        getPlayer().save();
        return plan;
    }

    public synchronized MiscSystemsProgress.RelicPresetPlan updateRelicPresetPlan(
            int planId, String name, Integer sourceType, Integer iconType, List<Integer> relicUids) {
        progress.normalize();
        var plan = progress.getRelicPresetPlans().get(planId);
        if (plan == null) return null;
        if (name != null) plan.setName(name.trim());
        if (sourceType != null) plan.setSourceType(sourceType);
        if (iconType != null) plan.setIconType(iconType);
        if (relicUids != null) plan.setRelicUids(sanitizeUniquePositive(relicUids));
        getPlayer().save();
        return plan;
    }

    public synchronized boolean deleteRelicPresetPlan(int planId) {
        progress.normalize();
        if (progress.getRelicPresetPlans().remove(planId) == null) return false;
        getPlayer().save();
        return true;
    }

    // ---- Relic SmartWear Plans & Pin Relics ----

    public synchronized List<MiscSystemsProgress.SmartWearPlan> getSmartWearPlans(int avatarId) {
        progress.normalize();
        List<MiscSystemsProgress.SmartWearPlan> out = new ArrayList<>();
        for (var p : progress.getSmartWearPlans().values()) {
            if (avatarId <= 0 || p.getAvatarId() == avatarId) out.add(p);
        }
        return out;
    }

    public synchronized MiscSystemsProgress.SmartWearPlan addSmartWearPlan(
            int avatarId, List<Integer> insideList, List<Integer> outsideList) {
        progress.normalize();
        if (avatarId <= 0 || progress.getSmartWearPlans().size() >= MAX_SMART_WEAR_PLANS) return null;
        int nextId = 1;
        while (progress.getSmartWearPlans().containsKey(nextId)) nextId++;
        var plan = new MiscSystemsProgress.SmartWearPlan();
        plan.setPlanId(nextId);
        plan.setAvatarId(avatarId);
        plan.setInsideRelicList(sanitizeUniquePositive(insideList));
        plan.setOutsideRelicList(sanitizeUniquePositive(outsideList));
        progress.getSmartWearPlans().put(nextId, plan);
        getPlayer().save();
        return plan;
    }

    public synchronized MiscSystemsProgress.SmartWearPlan updateSmartWearPlan(
            int planId, int avatarId, List<Integer> insideList, List<Integer> outsideList) {
        progress.normalize();
        var plan = progress.getSmartWearPlans().get(planId);
        if (plan == null) return null;
        if (avatarId > 0) plan.setAvatarId(avatarId);
        if (insideList != null) plan.setInsideRelicList(sanitizeUniquePositive(insideList));
        if (outsideList != null) plan.setOutsideRelicList(sanitizeUniquePositive(outsideList));
        getPlayer().save();
        return plan;
    }

    public synchronized boolean deleteSmartWearPlan(int planId) {
        progress.normalize();
        if (progress.getSmartWearPlans().remove(planId) == null) return false;
        getPlayer().save();
        return true;
    }

    public synchronized List<MiscSystemsProgress.SmartWearPin> getSmartWearPins(int avatarId) {
        progress.normalize();
        if (avatarId <= 0) {
            List<MiscSystemsProgress.SmartWearPin> all = new ArrayList<>();
            progress.getSmartWearPinsByAvatar().values().forEach(all::addAll);
            return all;
        }
        return new ArrayList<>(progress.getSmartWearPinsByAvatar().getOrDefault(avatarId, List.of()));
    }

    public synchronized MiscSystemsProgress.SmartWearPin updateSmartWearPin(
            int avatarId, int slotEnum, List<Integer> setIds, List<Integer> mainAffixIds, List<Integer> relicUids) {
        progress.normalize();
        if (avatarId <= 0) return null;
        var list = progress.getSmartWearPinsByAvatar().computeIfAbsent(avatarId, k -> new ArrayList<>());
        MiscSystemsProgress.SmartWearPin pin = null;
        for (var existing : list) {
            if (existing.getSlotEnum() == slotEnum) {
                pin = existing;
                break;
            }
        }
        if (pin == null) {
            pin = new MiscSystemsProgress.SmartWearPin();
            pin.setAvatarId(avatarId);
            pin.setSlotEnum(slotEnum);
            list.add(pin);
        }
        pin.setSetIds(sanitizeUniquePositive(setIds));
        pin.setMainAffixIds(sanitizeUniquePositive(mainAffixIds));
        pin.setRelicUids(sanitizeUniquePositive(relicUids));
        getPlayer().save();
        return pin;
    }

    public synchronized boolean deleteSmartWearPins(int avatarId, boolean deleteAll, List<Integer> slotEnums) {
        progress.normalize();
        if (avatarId <= 0) return false;
        var list = progress.getSmartWearPinsByAvatar().get(avatarId);
        if (list == null) return true;
        if (deleteAll) {
            list.clear();
        } else if (slotEnums != null && !slotEnums.isEmpty()) {
            Set<Integer> removeSlots = new LinkedHashSet<>(slotEnums);
            list.removeIf(p -> removeSlots.contains(p.getSlotEnum()));
        }
        getPlayer().save();
        return true;
    }

    // ---- Offering (奉納: non-GridFight offerings) ----

    public record OfferingSnapshot(int offeringId, int level, int levelExpRemainder, int totalExp, List<Integer> takenLevels) {}
    public record OfferingSubmitResult(int retcode, OfferingSnapshot snapshot) {}
    public record OfferingClaimResult(int retcode, OfferingSnapshot snapshot, List<GameItem> rewards) {}

    private static boolean isGridFightOffering(int offeringId) {
        try {
            return emu.lunarcore.game.gridfight.GridFightCatalog.get().offeringId == offeringId;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    public synchronized OfferingSnapshot getOfferingSnapshot(int offeringId) {
        progress.normalize();
        var data = PrioritySGameData.get();
        var typeEntry = data.offeringTypes().get(offeringId);
        var levels = data.offeringLevelsByType().getOrDefault(offeringId, List.of());
        var state = progress.getOfferingProgressMap().get(offeringId);
        int total = state != null ? Math.max(0, state.getTotalExp()) : 0;
        int level = 0;
        int rem = total;
        int maxLevel = typeEntry != null && typeEntry.maxLevel() > 0 ? typeEntry.maxLevel() : levels.size();
        for (var lv : levels) {
            if (lv.level() > maxLevel) break;
            int cost = Math.max(1, lv.itemCost());
            if (rem < cost) break;
            rem -= cost;
            level = lv.level();
        }
        if (level >= maxLevel) rem = 0;
        List<Integer> taken = state != null ? new ArrayList<>(state.getTakenRewardLevels()) : new ArrayList<>();
        if (!taken.isEmpty()) taken.sort(Integer::compareTo);
        return new OfferingSnapshot(offeringId, level, rem, total, taken);
    }

    public synchronized OfferingSubmitResult submitOfferingItem(int offeringId, int requestedCount) {
        progress.normalize();
        if (offeringId <= 0 || isGridFightOffering(offeringId)) {
            return new OfferingSubmitResult(1, null);
        }
        var data = PrioritySGameData.get();
        var typeEntry = data.offeringTypes().get(offeringId);
        if (typeEntry == null || typeEntry.itemId() <= 0) {
            return new OfferingSubmitResult(1, null);
        }
        var levels = data.offeringLevelsByType().getOrDefault(offeringId, List.of());
        int maxTotal = 0;
        for (var lv : levels) {
            if (typeEntry.maxLevel() > 0 && lv.level() > typeEntry.maxLevel()) break;
            maxTotal = Math.addExact(maxTotal, Math.max(0, lv.itemCost()));
        }
        var state = progress.getOfferingProgressMap().computeIfAbsent(offeringId, id -> {
            var s = new MiscSystemsProgress.OfferingProgress();
            s.setOfferingId(id);
            return s;
        });
        int remainingCap = Math.max(0, maxTotal - state.getTotalExp());
        if (remainingCap <= 0) {
            return new OfferingSubmitResult(1, getOfferingSnapshot(offeringId));
        }

        var mat = getPlayer().getInventory().getMaterialByItemId(typeEntry.itemId());
        int owned = mat != null ? mat.getCount() : 0;
        if (owned <= 0) {
            return new OfferingSubmitResult(1, getOfferingSnapshot(offeringId));
        }
        // If requestedCount <= 0 (client submits all available up to cap), use min(owned, remainingCap)
        int toConsume = requestedCount > 0 ? Math.min(requestedCount, remainingCap) : Math.min(owned, remainingCap);
        if (toConsume <= 0 || owned < toConsume) {
            return new OfferingSubmitResult(1, getOfferingSnapshot(offeringId));
        }
        if (!getPlayer().getInventory().removePileItem(typeEntry.itemId(), toConsume)) {
            return new OfferingSubmitResult(1, getOfferingSnapshot(offeringId));
        }
        state.setTotalExp(Math.addExact(state.getTotalExp(), toConsume));
        getPlayer().save();
        return new OfferingSubmitResult(0, getOfferingSnapshot(offeringId));
    }

    public synchronized OfferingClaimResult takeOfferingReward(int offeringId, List<Integer> requestedLevels) {
        progress.normalize();
        if (offeringId <= 0 || isGridFightOffering(offeringId)) {
            return new OfferingClaimResult(1, null, List.of());
        }
        var data = PrioritySGameData.get();
        if (!data.offeringTypes().containsKey(offeringId)) {
            return new OfferingClaimResult(1, null, List.of());
        }
        var snap = getOfferingSnapshot(offeringId);
        var levels = data.offeringLevelsByType().getOrDefault(offeringId, List.of());
        var state = progress.getOfferingProgressMap().computeIfAbsent(offeringId, id -> {
            var s = new MiscSystemsProgress.OfferingProgress();
            s.setOfferingId(id);
            return s;
        });

        List<Integer> targets = new ArrayList<>();
        if (requestedLevels != null && !requestedLevels.isEmpty()) {
            for (int lv : requestedLevels) {
                if (lv >= 1 && lv <= snap.level() && !state.getTakenRewardLevels().contains(lv) && !targets.contains(lv)) {
                    targets.add(lv);
                }
            }
        } else {
            for (int lv = 1; lv <= snap.level(); lv++) {
                if (!state.getTakenRewardLevels().contains(lv)) targets.add(lv);
            }
        }
        if (targets.isEmpty()) {
            return new OfferingClaimResult(1, snap, List.of());
        }

        List<GameItem> granted = new ArrayList<>();
        for (int lv : targets) {
            PrioritySGameData.OfferingLevelEntry entry = null;
            for (var candidate : levels) {
                if (candidate.level() == lv) { entry = candidate; break; }
            }
            if (entry == null) continue;
            if (entry.rewardId() > 0) {
                var rewardExcel = GameData.getRewardExcelMap().get(entry.rewardId());
                if (rewardExcel != null && rewardExcel.getRewards() != null) {
                    granted.addAll(getPlayer().getInventory().addItems(rewardExcel.getRewards(), true));
                }
            }
            state.getTakenRewardLevels().add(lv);
        }
        getPlayer().save();
        return new OfferingClaimResult(0, getOfferingSnapshot(offeringId), granted);
    }

    // ---- World Shop (CityShop) Cumulative Reward ----

    public record CityShopRewardResult(int retcode, int shopId, int level, List<GameItem> rewards) {}

    public synchronized void recordCityShopSpend(int shopId, int itemId, int amount) {
        if (shopId <= 0 || amount <= 0) return;
        var shop = PrioritySGameData.get().cityShops().get(shopId);
        if (shop == null) return;
        if (shop.itemId() > 0 && itemId > 0 && shop.itemId() != itemId) return;
        progress.normalize();
        int cur = progress.getCityShopTotalSpent().getOrDefault(shopId, 0);
        progress.getCityShopTotalSpent().put(shopId, Math.addExact(cur, amount));
        getPlayer().save();
    }

    public synchronized CityShopRewardResult takeCityShopReward(int shopId, int level) {
        progress.normalize();
        var data = PrioritySGameData.get();
        var shop = data.cityShops().get(shopId);
        if (shop == null || level < 1 || (shop.maxLevel() > 0 && level > shop.maxLevel())) {
            return new CityShopRewardResult(1, shopId, level, List.of());
        }
        var group = data.cityShopRewardsByGroup().get(shop.rewardGroupId());
        var entry = group != null ? group.get(level) : null;
        if (entry == null) {
            return new CityShopRewardResult(1, shopId, level, List.of());
        }
        var claimed = progress.getCityShopClaimedLevels().computeIfAbsent(shopId, k -> new LinkedHashSet<>());
        if (claimed.contains(level)) {
            return new CityShopRewardResult(1, shopId, level, List.of());
        }
        int spent = progress.getCityShopTotalSpent().getOrDefault(shopId, 0);
        if (spent < entry.totalItem()) {
            return new CityShopRewardResult(1, shopId, level, List.of());
        }
        List<GameItem> granted = List.of();
        if (entry.rewardId() > 0) {
            var rewardExcel = GameData.getRewardExcelMap().get(entry.rewardId());
            if (rewardExcel != null && rewardExcel.getRewards() != null) {
                granted = getPlayer().getInventory().addItems(rewardExcel.getRewards(), true);
            }
        }
        claimed.add(level);
        getPlayer().save();
        return new CityShopRewardResult(0, shopId, level, granted);
    }

    // ---- HeartDial / Clockwork (クロックトリック) ----

    public record HeartDialEmotionResult(int retcode, int scriptId, int emotionType) {}
    public record HeartDialDialogueResult(int retcode, int scriptId, int dialogueId, List<GameItem> rewards) {}

    public synchronized HeartDialEmotionResult changeHeartDialEmotion(int scriptId, int targetEmotion) {
        progress.normalize();
        if (scriptId <= 0 || !PrioritySGameData.get().heartDialScripts().containsKey(scriptId)) {
            return new HeartDialEmotionResult(1, scriptId, 0);
        }
        if (targetEmotion < 0 || targetEmotion > 4) {
            return new HeartDialEmotionResult(1, scriptId, 0);
        }
        var state = progress.getHeartDialScripts().computeIfAbsent(scriptId, id -> {
            var s = new MiscSystemsProgress.HeartDialScriptState();
            s.setScriptId(id);
            s.setStep(3); // Normal
            s.setUnlocked(true);
            return s;
        });
        state.setCurEmotionType(targetEmotion);
        getPlayer().save();
        return new HeartDialEmotionResult(0, scriptId, targetEmotion);
    }

    public synchronized int submitHeartDialEmotionItems(int scriptId, List<emu.lunarcore.data.common.ItemParam> costItems) {
        progress.normalize();
        if (scriptId <= 0 || !PrioritySGameData.get().heartDialScripts().containsKey(scriptId)) {
            return 1;
        }
        if (costItems != null && !costItems.isEmpty()) {
            // Atomic pre-check before any consumption
            if (!getPlayer().getInventory().hasItems(costItems)) {
                return 1;
            }
            getPlayer().getInventory().removeItemsByParams(costItems);
        }
        var state = progress.getHeartDialScripts().computeIfAbsent(scriptId, id -> {
            var s = new MiscSystemsProgress.HeartDialScriptState();
            s.setScriptId(id);
            return s;
        });
        state.setItemSubmitted(true);
        state.setUnlocked(true);
        state.setStep(3);
        getPlayer().save();
        return 0;
    }

    public synchronized HeartDialDialogueResult finishHeartDialDialogue(int scriptId, int dialogueId) {
        progress.normalize();
        if (scriptId <= 0 || dialogueId <= 0) {
            return new HeartDialDialogueResult(1, scriptId, dialogueId, List.of());
        }
        var data = PrioritySGameData.get();
        if (!data.heartDialScripts().containsKey(scriptId) && !data.heartDialDialogues().containsKey(dialogueId)) {
            return new HeartDialDialogueResult(1, scriptId, dialogueId, List.of());
        }
        List<GameItem> granted = List.of();
        if (progress.getHeartDialFinishedDialogues().add(dialogueId)) {
            var dlg = data.heartDialDialogues().get(dialogueId);
            if (dlg != null && dlg.rewardId() > 0) {
                var rewardExcel = GameData.getRewardExcelMap().get(dlg.rewardId());
                if (rewardExcel != null && rewardExcel.getRewards() != null) {
                    granted = getPlayer().getInventory().addItems(rewardExcel.getRewards(), true);
                }
            }
            getPlayer().save();
        }
        return new HeartDialDialogueResult(0, scriptId, dialogueId, granted);
    }

    public synchronized boolean traceHeartDialScript(int scriptId, int step) {
        progress.normalize();
        if (scriptId > 0 && !PrioritySGameData.get().heartDialScripts().containsKey(scriptId)) {
            return false;
        }
        progress.setHeartDialTracedScriptId(scriptId);
        progress.setHeartDialTracedStep(step);
        getPlayer().save();
        return true;
    }

    // ---- MapRotation Charger ----

    public synchronized int rechargeMapRotationEnergy() {
        progress.normalize();
        int maxEnergy = 4;
        progress.setMapRotationEnergy(maxEnergy);
        getPlayer().save();
        return maxEnergy;
    }

    private static List<Integer> sanitizeUniquePositive(List<Integer> raw) {
        List<Integer> out = new ArrayList<>();
        if (raw == null) return out;
        for (int v : raw) {
            if (v > 0 && !out.contains(v)) out.add(v);
        }
        return out;
    }
}
