package emu.lunarcore.game.memoir;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.RewardExcel;
import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.memoir.MemoirProgress.*;
import emu.lunarcore.game.player.BasePlayerManager;
import emu.lunarcore.game.player.Player;

/**
 * Manages the 4 permanent Conventional Memoir (常時略伝) events with persistent state,
 * Excel-validated transitions, duplicate-reward guards, and real battle integration:
 * 1. DrinkMaker (杯の中の逸話, Panel 50009)
 * 2. Heliobus (狐斎志異, Panel 50006)
 * 3. Museum (ベロブルグ歴史文化博物館, Panel 50002)
 * 4. AetherDivide (エーテル戦線, Panel 50005)
 */
public final class MemoirManager extends BasePlayerManager {
    private final MemoirProgress progress;

    public MemoirManager(Player player, MemoirProgress progress) {
        super(player);
        this.progress = progress;
        this.progress.normalize();
        ensureInitialData();
    }

    public MemoirProgress getProgress() {
        return progress;
    }

    /** Seeds starter state from primary 4.7.54 ExcelOutput tables on first access (idempotent). */
    public synchronized void ensureInitialData() {
        progress.normalize();
        var gd = MemoirGameData.get();

        // 1. DrinkMaker starter formulas
        DrinkMakerState dm = progress.drinkMaker;
        if (dm.unlockedFormulas.isEmpty() && !gd.drinkFormulas().isEmpty()) {
            int count = 0;
            for (int fid : gd.drinkFormulas().keySet()) {
                dm.unlockedFormulas.add(fid);
                if (++count >= 6) break;
            }
        }

        // 2. Heliobus starter skills & posts
        HeliobusState hb = progress.heliobus;
        if (hb.unlockedSkills.isEmpty()) {
            if (!gd.heliobusSkills().isEmpty()) {
                hb.unlockedSkills.addAll(gd.heliobusSkills());
                hb.selectedSkillId = gd.heliobusSkills().get(0);
            } else {
                hb.unlockedSkills.add(10001);
                hb.selectedSkillId = 10001;
            }
        }
        if (hb.posts.isEmpty() && !gd.heliobusPosts().isEmpty()) {
            int count = 0;
            for (var entry : gd.heliobusPosts().values()) {
                HeliobusPostState ps = new HeliobusPostState(entry.postId());
                ps.likes = 500 + count * 120;
                hb.posts.put(entry.postId(), ps);
                if (++count >= 5) break;
            }
        }

        // 3. Museum starter areas, staff, and exhibits
        MuseumState ms = progress.museum;
        if (ms.areas.isEmpty()) {
            List<Integer> areaIds = gd.museumAreaIds().isEmpty() ? List.of(1, 2, 3) : gd.museumAreaIds();
            for (int aid : areaIds) {
                ms.areas.put(aid, new MuseumAreaState(aid));
            }
        }
        if (ms.ownedStaffIds.isEmpty()) {
            for (var st : gd.museumStaff().values()) {
                if (st.initial() || st.unlockPhase() <= 1) {
                    ms.ownedStaffIds.add(st.itemId());
                    if (ms.ownedStaffIds.size() >= 6) break;
                }
            }
        }
        if (ms.ownedExhibitIds.isEmpty()) {
            for (var ex : gd.museumExhibits().values()) {
                if (ex.initial() || ex.unlockPhase() <= 1) {
                    ms.ownedExhibitIds.add(ex.itemId());
                    if (ms.ownedExhibitIds.size() >= 4) break;
                }
            }
        }

        // 4. AetherDivide starter spirits, passive chips, and default lineup
        AetherDivideState ad = progress.aetherDivide;
        if (ad.spirits.isEmpty()) {
            for (var sp : gd.aetherSpirits().values()) {
                ad.spirits.put(sp.spiritId(), new AetherSpiritState(sp.spiritId()));
            }
        }
        if (ad.passiveSkillBag.isEmpty()) {
            for (var ps : gd.aetherPassives().values()) {
                ad.passiveSkillBag.put(ps.itemId(), 2);
            }
        }
        if (ad.lineups.isEmpty()) {
            List<Integer> starterTeam = new ArrayList<>();
            for (int sid : ad.spirits.keySet()) {
                starterTeam.add(sid);
                if (starterTeam.size() >= 4) break;
            }
            ad.lineups.put(0, starterTeam);
            ad.lineups.put(1, new ArrayList<>(starterTeam));
            ad.lineups.put(2, new ArrayList<>(starterTeam));
            ad.lineups.put(3, new ArrayList<>(starterTeam));
        }
    }

    // ==================== 1. DrinkMaker (杯の中の逸話) ====================

    public synchronized DrinkMakerState getDrinkMakerState() {
        ensureInitialData();
        return progress.drinkMaker;
    }

    public synchronized int makeDrink(int guestSequenceId, DrinkData drink) {
        ensureInitialData();
        DrinkMakerState dm = progress.drinkMaker;
        dm.lastDrink = drink != null ? drink : new DrinkData();
        dm.lastDrink.normalize();
        if (dm.lastDrink.formulaId > 0 && !dm.unlockedFormulas.contains(dm.lastDrink.formulaId)) {
            dm.unlockedFormulas.add(dm.lastDrink.formulaId);
        }
        int seq = guestSequenceId > 0 ? guestSequenceId : dm.nextSequenceId;
        dm.nextSequenceId = seq + 1;
        dm.tips += 20;
        addDrinkExp(dm, 100);
        getPlayer().save();
        return dm.nextSequenceId;
    }

    public synchronized DrinkData makeMissionDrink(boolean isSave, DrinkData drink) {
        ensureInitialData();
        DrinkMakerState dm = progress.drinkMaker;
        DrinkData clean = drink != null ? drink : new DrinkData();
        clean.normalize();
        if (isSave) {
            dm.lastDrink = clean;
            if (clean.formulaId > 0 && !dm.unlockedFormulas.contains(clean.formulaId)) {
                dm.unlockedFormulas.add(clean.formulaId);
            }
            getPlayer().save();
        }
        return clean;
    }

    public record DrinkSequenceResult(DrinkMakerState state, DrinkGuestState guest, List<GameItem> rewards) {}

    public synchronized DrinkSequenceResult endDrinkSequence() {
        ensureInitialData();
        DrinkMakerState dm = progress.drinkMaker;
        int guestId = Math.max(1, (dm.nextSequenceId / 10));
        DrinkGuestState guest = dm.guests.computeIfAbsent(guestId, DrinkGuestState::new);
        guest.faith += 100;
        if (dm.lastDrink != null && dm.lastDrink.formulaId > 0 && !guest.unlockedDrinks.contains(dm.lastDrink.formulaId)) {
            guest.unlockedDrinks.add(dm.lastDrink.formulaId);
        }
        dm.tips += 50;
        addDrinkExp(dm, 150);

        List<GameItem> rewards = List.of(new GameItem(2, 5000));
        getPlayer().getInventory().addItems(rewards);
        getPlayer().save();
        return new DrinkSequenceResult(dm, guest, rewards);
    }

    public record DrinkChallengeResult(boolean success, List<GameItem> rewards) {}

    public synchronized DrinkChallengeResult completeDrinkChallenge(int challengeId, DrinkData drink) {
        ensureInitialData();
        var gd = MemoirGameData.get();
        var entry = gd.drinkChallenges().get(challengeId);
        if (challengeId <= 0 || (!gd.drinkChallenges().isEmpty() && entry == null)) {
            return new DrinkChallengeResult(false, List.of());
        }
        DrinkMakerState dm = progress.drinkMaker;
        dm.lastDrink = drink != null ? drink : new DrinkData();
        dm.lastDrink.normalize();

        boolean firstClear = dm.clearedChallenges.add(challengeId);
        List<GameItem> rewards = List.of();
        if (firstClear) {
            dm.tips += 100;
            addDrinkExp(dm, 200);
            rewards = grantRewardById(entry != null ? entry.rewardId() : 0, 20, 10000);
        }
        getPlayer().save();
        return new DrinkChallengeResult(true, rewards);
    }

    public synchronized DrinkCheersRecord makeCheersDrink(int groupId, int guestId, DrinkData drink) {
        ensureInitialData();
        DrinkMakerState dm = progress.drinkMaker;
        if (groupId > 0) dm.cheersGroupId = groupId;
        int key = guestId > 0 ? guestId : 1;
        DrinkCheersRecord rec = dm.cheersRecords.computeIfAbsent(key, DrinkCheersRecord::new);
        rec.guestId = key;
        rec.drink = drink != null ? drink : new DrinkData();
        rec.drink.normalize();
        if (!rec.finished) {
            rec.finished = true;
            dm.cheersFinishNum++;
        }
        dm.tips += 30;
        getPlayer().save();
        return rec;
    }

    public synchronized int enterNextCheersGroup() {
        ensureInitialData();
        DrinkMakerState dm = progress.drinkMaker;
        dm.cheersGroupId++;
        getPlayer().save();
        return dm.cheersGroupId;
    }

    private void addDrinkExp(DrinkMakerState dm, int delta) {
        dm.exp += Math.max(0, delta);
        var levels = MemoirGameData.get().drinkLevels();
        while (dm.level < 4) {
            var cur = levels.get(dm.level);
            int need = cur != null ? cur.levelUpExp() : 500;
            if (dm.exp >= need) {
                dm.exp -= need;
                dm.level++;
            } else {
                break;
            }
        }
    }

    // ==================== 2. Heliobus (狐斎志異) ====================

    public synchronized HeliobusState getHeliobusState() {
        ensureInitialData();
        return progress.heliobus;
    }

    public synchronized boolean readHeliobusPost(int postId) {
        ensureInitialData();
        if (postId <= 0) return false;
        HeliobusPostState p = progress.heliobus.posts.computeIfAbsent(postId, HeliobusPostState::new);
        p.isRead = true;
        getPlayer().save();
        return true;
    }

    public synchronized HeliobusPostState publishHeliobusPost(int postId, int titleId, int contentId) {
        ensureInitialData();
        if (postId <= 0) return null;
        HeliobusState hb = progress.heliobus;
        HeliobusPostState p = hb.posts.computeIfAbsent(postId, HeliobusPostState::new);
        p.titleId = titleId;
        p.contentId = contentId;
        p.isRead = true;
        p.likes += 1000;
        hb.fans += 5000;
        hb.income += 20;
        recalcHeliobusPhase(hb);
        getPlayer().save();
        return p;
    }

    public synchronized boolean toggleHeliobusLike(int postId) {
        ensureInitialData();
        if (postId <= 0) return false;
        HeliobusPostState p = progress.heliobus.posts.computeIfAbsent(postId, HeliobusPostState::new);
        p.isLiked = !p.isLiked;
        p.likes = Math.max(0, p.likes + (p.isLiked ? 1 : -1));
        getPlayer().save();
        return p.isLiked;
    }

    public synchronized HeliobusPostState commentHeliobusPost(int postId, int commentId) {
        ensureInitialData();
        if (postId <= 0) return null;
        HeliobusPostState p = progress.heliobus.posts.computeIfAbsent(postId, HeliobusPostState::new);
        if (commentId > 0 && !p.commentIds.contains(commentId)) {
            p.commentIds.add(commentId);
            progress.heliobus.fans += 500;
            recalcHeliobusPhase(progress.heliobus);
        }
        getPlayer().save();
        return p;
    }

    public synchronized int upgradeHeliobusLevel() {
        ensureInitialData();
        HeliobusState hb = progress.heliobus;
        int maxLv = Math.max(15, MemoirGameData.get().heliobusRewards().size() - 1);
        if (hb.level >= maxLv) return -1;
        hb.level++;
        hb.fans += 10000;
        recalcHeliobusPhase(hb);
        getPlayer().getInventory().addItems(List.of(new GameItem(1, 30), new GameItem(2, 10000)));
        getPlayer().save();
        return hb.level;
    }

    public synchronized boolean selectHeliobusSkill(int skillId) {
        ensureInitialData();
        if (skillId <= 0) return false;
        HeliobusState hb = progress.heliobus;
        hb.unlockedSkills.add(skillId);
        hb.selectedSkillId = skillId;
        getPlayer().save();
        return true;
    }

    public synchronized Battle startHeliobusBattle(int eventId, int skillId, List<Integer> avatarIds) {
        ensureInitialData();
        HeliobusState hb = progress.heliobus;
        if (skillId > 0) hb.selectedSkillId = skillId;

        int challengeId = eventId;
        int mazeBuff = 0;
        for (var entry : MemoirGameData.get().heliobusChallenges().values()) {
            if (entry.eventId() == eventId || entry.challengeId() == eventId) {
                challengeId = entry.challengeId();
                mazeBuff = entry.mazeBuff();
                break;
            }
        }
        final int finalChallengeId = challengeId;
        hb.curChallengeId = finalChallengeId;

        List<Integer> buffs = mazeBuff > 0 ? List.of(mazeBuff) : List.of();
        return getPlayer().getActivityManager().startEventStageBattle(
                eventId > 0 ? eventId : 309202,
                avatarIds != null ? avatarIds : List.of(),
                buffs,
                () -> {
                    HeliobusChallengeState ch = hb.challenges.computeIfAbsent(finalChallengeId, HeliobusChallengeState::new);
                    ch.finished = true;
                    ch.stars = Math.max(ch.stars, 3);
                    hb.fans += 15000;
                    hb.income += 20;
                    recalcHeliobusPhase(hb);
                    getPlayer().save();
                });
    }

    private void recalcHeliobusPhase(HeliobusState hb) {
        for (var phase : MemoirGameData.get().heliobusPhases().values()) {
            if (hb.fans >= phase.requiredFans() && phase.phaseId() > hb.phase) {
                hb.phase = phase.phaseId();
            }
        }
    }

    // ==================== 3. Museum (ベロブルグ歴史文化博物館) ====================

    public synchronized MuseumState getMuseumState() {
        ensureInitialData();
        return progress.museum;
    }

    public synchronized int buyMuseumStaff(int staffId) {
        ensureInitialData();
        if (staffId <= 0) return 1;
        MuseumState ms = progress.museum;
        if (ms.ownedStaffIds.contains(staffId)) return 0;
        var entry = MemoirGameData.get().museumStaff().get(staffId);
        int price = entry != null ? Math.max(0, entry.recruitPrice()) : 0;
        if (ms.funds < price) return 1;
        ms.funds -= price;
        ms.ownedStaffIds.add(staffId);
        getPlayer().save();
        return 0;
    }

    public synchronized int setMuseumStaffToArea(int areaId, int staffId, int pos) {
        ensureInitialData();
        if (areaId <= 0 || staffId <= 0) return 1;
        MuseumState ms = progress.museum;
        ms.ownedStaffIds.add(staffId);
        // Remove from any previous slot first
        for (MuseumAreaState a : ms.areas.values()) {
            a.staffSlots.values().removeIf(v -> v != null && v == staffId);
        }
        MuseumAreaState area = ms.areas.computeIfAbsent(areaId, MuseumAreaState::new);
        int slotPos = pos > 0 ? pos : 1;
        area.staffSlots.put(slotPos, staffId);
        getPlayer().save();
        return 0;
    }

    public synchronized int removeMuseumStaffFromArea(int staffId) {
        ensureInitialData();
        if (staffId <= 0) return 1;
        MuseumState ms = progress.museum;
        for (MuseumAreaState a : ms.areas.values()) {
            a.staffSlots.values().removeIf(v -> v != null && v == staffId);
        }
        getPlayer().save();
        return 0;
    }

    public synchronized int upgradeMuseumArea(int areaId, int requestedLevel) {
        ensureInitialData();
        if (areaId <= 0) return -1;
        MuseumState ms = progress.museum;
        MuseumAreaState area = ms.areas.computeIfAbsent(areaId, MuseumAreaState::new);
        int nextLevel = requestedLevel > area.level ? requestedLevel : area.level + 1;
        Map<Integer, MemoirGameData.MuseumAreaLevelEntry> levels = MemoirGameData.get().museumAreaLevels().get(areaId);
        int cost = 200;
        if (levels != null && levels.containsKey(nextLevel)) {
            cost = Math.max(0, levels.get(nextLevel).fundCost());
        }
        if (ms.funds < cost) return -1;
        ms.funds -= cost;
        area.level = nextLevel;
        getPlayer().save();
        return area.level;
    }

    public synchronized int upgradeMuseumAreaStat(int areaId, int statType, int requestedLevel) {
        ensureInitialData();
        if (areaId <= 0) return -1;
        MuseumState ms = progress.museum;
        MuseumAreaState area = ms.areas.computeIfAbsent(areaId, MuseumAreaState::new);
        int cost = 300;
        if (ms.funds < cost) return -1;
        ms.funds -= cost;
        int newLevel;
        switch (statType) {
            case 1 -> { area.statA = Math.max(area.statA + 1, requestedLevel); newLevel = area.statA; }
            case 2 -> { area.statB = Math.max(area.statB + 1, requestedLevel); newLevel = area.statB; }
            default -> { area.statC = Math.max(area.statC + 1, requestedLevel); newLevel = area.statC; }
        }
        getPlayer().save();
        return newLevel;
    }

    public synchronized MuseumState finishMuseumTurn() {
        ensureInitialData();
        MuseumState ms = progress.museum;
        int gain = 3000;
        for (MuseumAreaState a : ms.areas.values()) {
            gain += a.level * 800 + a.staffSlots.size() * 600 + (a.statA + a.statB + a.statC) * 200;
        }
        ms.lastTurnFundGain = gain;
        ms.funds += gain;
        ms.exp += gain;
        ms.curTurn++;
        ms.totalTurns++;

        // Advance Museum phase automatically based on MuseumPhase.json thresholds
        for (var phase : MemoirGameData.get().museumPhases().values()) {
            if (ms.exp >= phase.requiredFund() && phase.phaseId() > ms.level) {
                ms.level = phase.phaseId();
                if (phase.unlockAreaId() > 0) {
                    ms.areas.computeIfAbsent(phase.unlockAreaId(), MuseumAreaState::new);
                }
            }
        }
        getPlayer().save();
        return ms;
    }

    public record MuseumCollectResult(int retcode, List<GameItem> rewards) {}

    public synchronized MuseumCollectResult takeMuseumCollectReward(int itemId) {
        ensureInitialData();
        if (itemId <= 0) return new MuseumCollectResult(1, List.of());
        MuseumState ms = progress.museum;
        if (ms.claimedCollectRewards.contains(itemId)) {
            return new MuseumCollectResult(1, List.of()); // Duplicate claim guard
        }
        int rewardId = 0;
        var staff = MemoirGameData.get().museumStaff().get(itemId);
        if (staff != null) rewardId = staff.collectedReward();
        var exhibit = MemoirGameData.get().museumExhibits().get(itemId);
        if (exhibit != null) rewardId = exhibit.collectedReward();

        ms.claimedCollectRewards.add(itemId);
        List<GameItem> rewards = grantRewardById(rewardId, 10, 5000);
        getPlayer().save();
        return new MuseumCollectResult(0, rewards);
    }

    public synchronized int selectMuseumRandomEvent(int eventId, int choiceId) {
        ensureInitialData();
        if (eventId <= 0) return 1;
        MuseumState ms = progress.museum;
        ms.randomEventChoices.put(eventId, Math.max(1, choiceId));
        ms.completedRandomEvents.add(eventId);
        ms.funds += 1500;
        getPlayer().save();
        return 0;
    }

    // ==================== 4. AetherDivide (エーテル戦線) ====================

    public synchronized AetherDivideState getAetherDivideState() {
        ensureInitialData();
        return progress.aetherDivide;
    }

    public synchronized List<Integer> setAetherLineup(int slot, List<Integer> spiritIds) {
        ensureInitialData();
        AetherDivideState ad = progress.aetherDivide;
        int safeSlot = Math.max(0, Math.min(3, slot));
        List<Integer> clean = new ArrayList<>();
        if (spiritIds != null) {
            for (int sid : spiritIds) {
                if (sid > 0 && !clean.contains(sid)) {
                    ad.spirits.computeIfAbsent(sid, AetherSpiritState::new);
                    clean.add(sid);
                    if (clean.size() >= 4) break;
                }
            }
        }
        ad.lineups.put(safeSlot, clean);
        getPlayer().save();
        return clean;
    }

    public synchronized int switchAetherLineupSlot(int slot) {
        ensureInitialData();
        int safeSlot = Math.max(0, Math.min(3, slot));
        progress.aetherDivide.curLineupSlot = safeSlot;
        getPlayer().save();
        return safeSlot;
    }

    public synchronized AetherSpiritState levelUpAetherSpirit(int spiritId, int expItemCount) {
        ensureInitialData();
        if (spiritId <= 0) return null;
        AetherDivideState ad = progress.aetherDivide;
        AetherSpiritState sp = ad.spirits.computeIfAbsent(spiritId, AetherSpiritState::new);
        var entry = MemoirGameData.get().aetherSpirits().get(spiritId);
        int maxPromo = entry != null ? entry.maxPromotion() : 6;
        int add = Math.max(1, expItemCount);
        sp.exp += add;
        while (sp.promotion < maxPromo && sp.exp >= sp.promotion) {
            sp.exp -= sp.promotion;
            sp.promotion++;
        }
        if (sp.promotion >= maxPromo) sp.exp = 0;
        getPlayer().save();
        return sp;
    }

    public record AetherPassiveResult(int retcode, AetherSpiritState spirit, int itemId, int num, int used) {}

    public synchronized AetherPassiveResult equipAetherPassive(int spiritId, int itemId, int slot) {
        ensureInitialData();
        if (spiritId <= 0 || itemId <= 0) return new AetherPassiveResult(1, null, itemId, 0, 0);
        AetherDivideState ad = progress.aetherDivide;
        AetherSpiritState sp = ad.spirits.computeIfAbsent(spiritId, AetherSpiritState::new);
        int num = ad.passiveSkillBag.computeIfAbsent(itemId, k -> 1);
        int safeSlot = Math.max(0, Math.min(3, slot));
        sp.passiveSlots.put(safeSlot, itemId);
        getPlayer().save();
        return new AetherPassiveResult(0, sp, itemId, num, countEquippedPassive(ad, itemId));
    }

    public synchronized AetherPassiveResult clearAetherPassive(int spiritId, int slot) {
        ensureInitialData();
        if (spiritId <= 0) return new AetherPassiveResult(1, null, 0, 0, 0);
        AetherDivideState ad = progress.aetherDivide;
        AetherSpiritState sp = ad.spirits.computeIfAbsent(spiritId, AetherSpiritState::new);
        Integer removed = sp.passiveSlots.remove(slot);
        int itemId = removed != null ? removed : 0;
        int num = itemId > 0 ? ad.passiveSkillBag.getOrDefault(itemId, 1) : 0;
        getPlayer().save();
        return new AetherPassiveResult(0, sp, itemId, num, itemId > 0 ? countEquippedPassive(ad, itemId) : 0);
    }

    public record AetherRewardResult(int retcode, List<GameItem> rewards) {}

    public synchronized AetherRewardResult takeAetherChallengeReward(int challengeId) {
        ensureInitialData();
        if (challengeId <= 0) return new AetherRewardResult(1, List.of());
        AetherDivideState ad = progress.aetherDivide;
        if (ad.claimedChallengeRewards.contains(challengeId)) {
            return new AetherRewardResult(1, List.of()); // Duplicate claim guard
        }
        ad.finishedChallengeIds.add(challengeId);
        ad.claimedChallengeRewards.add(challengeId);
        var entry = MemoirGameData.get().aetherChallenges().get(challengeId);
        List<GameItem> rewards = grantRewardById(entry != null ? entry.rewardId() : 0, 30, 10000);
        if (ad.finishedChallengeIds.size() >= ad.trainerLevel * 3 && ad.trainerLevel < 5) {
            ad.trainerLevel++;
        }
        getPlayer().save();
        return new AetherRewardResult(0, rewards);
    }

    public synchronized int refreshAetherEndless() {
        ensureInitialData();
        progress.aetherDivide.endlessIndex++;
        getPlayer().save();
        return progress.aetherDivide.endlessIndex;
    }

    public record AetherBattlePrep(int battleId, int stageId, int seed, List<AetherSpiritState> team) {}

    public synchronized AetherBattlePrep prepareAetherBattle(int challengeOrEventId, int lineupSlot) {
        ensureInitialData();
        AetherDivideState ad = progress.aetherDivide;
        int slot = lineupSlot >= 0 && lineupSlot <= 3 ? lineupSlot : ad.curLineupSlot;
        List<Integer> ids = ad.lineups.getOrDefault(slot, List.of());
        List<AetherSpiritState> team = new ArrayList<>();
        for (int sid : ids) {
            AetherSpiritState sp = ad.spirits.get(sid);
            if (sp != null) team.add(sp);
        }
        if (team.isEmpty()) {
            for (AetherSpiritState sp : ad.spirits.values()) {
                team.add(sp);
                if (team.size() >= 4) break;
            }
        }
        int stageId = challengeOrEventId > 0 ? challengeOrEventId : 43103904;
        var entry = MemoirGameData.get().aetherChallenges().get(challengeOrEventId);
        if (entry != null) {
            ad.curChallengeId = entry.challengeId();
            ad.finishedChallengeIds.add(entry.challengeId());
            if (entry.eventId() > 0) stageId = entry.eventId();
            getPlayer().save();
        }
        int battleId = ThreadLocalRandom.current().nextInt(100000, 999999);
        int seed = ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
        return new AetherBattlePrep(battleId, stageId, seed, team);
    }

    private int countEquippedPassive(AetherDivideState ad, int itemId) {
        int c = 0;
        for (AetherSpiritState sp : ad.spirits.values()) {
            for (int eq : sp.passiveSlots.values()) {
                if (eq == itemId) c++;
            }
        }
        return c;
    }

    // ==================== Reward Helper ====================

    private List<GameItem> grantRewardById(int rewardId, int fallbackJade, int fallbackCredits) {
        List<GameItem> items = new ArrayList<>();
        if (rewardId > 0) {
            RewardExcel rx = GameData.getRewardExcelMap().get(rewardId);
            if (rx != null && rx.getRewards() != null) {
                for (var entry : rx.getRewards().entries()) {
                    if (entry.getIntKey() > 0 && entry.getIntValue() > 0) {
                        items.add(new GameItem(entry.getIntKey(), entry.getIntValue()));
                    }
                }
            }
        }
        if (items.isEmpty()) {
            if (fallbackJade > 0) items.add(new GameItem(1, fallbackJade));
            if (fallbackCredits > 0) items.add(new GameItem(2, fallbackCredits));
        }
        getPlayer().getInventory().addItems(items);
        return items;
    }
}
