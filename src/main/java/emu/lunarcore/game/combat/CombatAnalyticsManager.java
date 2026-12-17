package emu.lunarcore.game.combat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import emu.lunarcore.LunarCore;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.config.AnchorInfo;
import emu.lunarcore.data.config.FloorInfo;
import emu.lunarcore.data.config.GroupInfo;
import emu.lunarcore.data.config.MonsterInfo;
import emu.lunarcore.data.excel.AvatarExcel;
import emu.lunarcore.data.excel.MazePlaneExcel;
import emu.lunarcore.data.excel.NpcMonsterExcel;
import emu.lunarcore.game.avatar.GameAvatar;
import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.battle.CustomBattleStage;
import emu.lunarcore.game.combat.CombatAnalyticsData.*;
import emu.lunarcore.game.player.BasePlayerManager;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.scene.entity.EntityMonster;
import emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus;
import emu.lunarcore.server.game.ClientLuaCombat;
import emu.lunarcore.server.packet.SessionState;
import emu.lunarcore.util.JsonUtils;
import emu.lunarcore.util.Position;

/**
 * Manages:
 * 1. Custom sandbox / dummy battles (/sim) using a verified clean vanilla StageID (2011110 / 202110010)
 * 2. Turn-based battle report capture from 4.7.54 BattleStatistics (no /s DPS clutter)
 * 3. Persistent 5-slot per-player team benchmark storage & comparison synced live to the post-battle Tablet UI
 */
public final class CombatAnalyticsManager extends BasePlayerManager {
    /** Verified 4.7.54 clean Mainline stages: Release=true, SubLevelGraphs=[], StageAbilityConfig=[], no _CreateBattleEvent. */
    public static final int CLEAN_SANDBOX_STAGE_PRIMARY = 2011110;
    public static final int CLEAN_SANDBOX_STAGE_FALLBACK = 202110010;

    /** Combat arena candidates: {planeId, floorId, entryId} with monster spawn frames and valid start anchors. */
    private static final int[][] ARENA_CANDIDATES = {
            {20001, 20001001, 2000101}, // Herta Space Station - Base Zone
            {20002, 20002001, 2000201}, // Herta Space Station - Storage Zone
            {20101, 20101001, 2010101}  // Jarilo-VI - Outlying Snow Plains
    };

    private static final ScheduledExecutorService DELAY_EXECUTOR =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "CombatAnalytics-Delay");
                t.setDaemon(true);
                return t;
            });

    private static volatile Map<String, String> jpTextMapCache;

    private final CombatAnalyticsData data;
    private final CombatSandboxConfig sandboxConfig = new CombatSandboxConfig();
    private volatile int activeSandboxBattleId = -1;
    private volatile CombatSandboxConfig activeBattleConfig;
    private final List<RoundDamageRecord> pendingLiveRounds = new ArrayList<>();

    public CombatAnalyticsManager(Player player, CombatAnalyticsData data) {
        super(player);
        this.data = data;
        this.data.normalize();
    }

    public CombatAnalyticsData getData() {
        return data;
    }

    public CombatSandboxConfig getSandboxConfig() {
        return sandboxConfig;
    }

    public synchronized boolean isHudEnabled() {
        return data.hudEnabled;
    }

    public synchronized void setHudEnabled(boolean enabled) {
        data.hudEnabled = enabled;
        getPlayer().save();
        if (getPlayer().getSession() != null) {
            ClientLuaCombat.sendMonitorToggle(getPlayer().getSession(), enabled);
        }
    }

    public synchronized boolean isTabletAutoOpen() {
        return data.tabletAutoOpen;
    }

    public synchronized void setTabletAutoOpen(boolean enabled) {
        data.tabletAutoOpen = enabled;
        getPlayer().save();
        if (getPlayer().getSession() != null) {
            ClientLuaCombat.sendTabletSync(getPlayer().getSession(), getPlayer(), false);
        }
    }

    public synchronized void openTablet() {
        openTablet(0);
    }

    public synchronized void openTablet(int tabIndex) {
        if (getPlayer().getSession() != null) {
            ClientLuaCombat.sendTabletOpen(getPlayer().getSession(), getPlayer(), true, tabIndex);
        }
    }

    public synchronized void closeTablet() {
        if (getPlayer().getSession() != null) {
            ClientLuaCombat.sendTabletOpen(getPlayer().getSession(), getPlayer(), false);
        }
    }

    public synchronized void syncTabletNow(boolean autoOpen) {
        if (getPlayer().getSession() != null) {
            ClientLuaCombat.sendTabletSync(getPlayer().getSession(), getPlayer(), autoOpen);
        }
    }

    /** Sends Tablet sync immediately AND retries once 2.2s later so battle->field scene transition never drops it. */
    public synchronized void schedulePostBattleTabletSync(boolean autoOpen) {
        final var session = getPlayer().getSession();
        if (session == null) return;
        ClientLuaCombat.sendTabletSync(session, getPlayer(), autoOpen);
        DELAY_EXECUTOR.schedule(() -> {
            try {
                if (session.getState() == SessionState.ACTIVE && session.getPlayer() == getPlayer()) {
                    ClientLuaCombat.sendTabletSync(session, getPlayer(), autoOpen);
                }
            } catch (Exception ignored) {}
        }, 2200L, TimeUnit.MILLISECONDS);
    }

    /**
     * Merges silent live client battle telemetry (/dps _live) into lastReport.
     * Enriches per-round breakdowns on normal wins AND provides full report fallback when Retreat zeroes BattleStatistics.
     */
    public synchronized void recordLiveBattleTelemetry(int roundsElapsed, double totalAv,
                                                       List<RoundDamageRecord> rounds,
                                                       List<AvatarDamageRecord> liveAvatars) {
        double liveTotal = 0.0;
        if (liveAvatars != null) {
            for (var a : liveAvatars) liveTotal += a.totalDamage;
        }
        if (liveTotal <= 0 && rounds != null) {
            for (var rd : rounds) liveTotal += rd.roundDamage;
        }
        if (liveTotal <= 0) return;

        long now = System.currentTimeMillis();
        boolean recentReportExists = (data.lastReport != null && (now - data.lastReport.timestampMs) <= 20_000L);
        if (recentReportExists && data.lastReport.totalDamage > 0) {
            // Enrich existing BattleStatistics report with exact live per-round breakdown & AV
            CombatReport r = data.lastReport;
            if (rounds != null && !rounds.isEmpty()) {
                r.rounds.clear();
                r.rounds.addAll(rounds);
            }
            if (roundsElapsed > r.roundsElapsed) {
                r.roundsElapsed = roundsElapsed;
            }
            if (totalAv > r.totalActionValue) {
                r.totalActionValue = totalAv;
            }
            r.dmgPerRound = r.totalDamage / Math.max(1, r.roundsElapsed);
            r.dpav = r.totalActionValue > 0 ? (r.totalDamage / r.totalActionValue) : r.dpav;
            getPlayer().save();
            syncTabletNow(false);
            return;
        }

        // Fallback when client retreated (BATTLE_END_QUIT) and BattleStatistics reported 0 damage
        CombatReport r = recentReportExists ? data.lastReport : new CombatReport();
        if (!recentReportExists) {
            r.timestampMs = now;
            r.endStatus = "QUIT";
            r.scenarioSummary = sandboxConfig.armed ? sandboxConfig.describe() : "ライブ計測バトル";
            r.roundsLimit = sandboxConfig.armed ? sandboxConfig.roundsLimit : 0;
        }
        if (r.team.isEmpty() && getPlayer().getLineupManager() != null && getPlayer().getCurrentLineup() != null) {
            for (int avId : getPlayer().getCurrentLineup().getAvatars()) {
                GameAvatar av = getPlayer().getAvatarById(avId);
                if (av == null) continue;
                int lcId = av.getEquipment() != null ? av.getEquipment().getItemId() : 0;
                r.team.add(new TeamMemberSnapshot(avId, resolveAvatarName(avId), av.getLevel(), av.getRank(), lcId));
            }
        }
        r.avatars.clear();
        if (liveAvatars != null && !liveAvatars.isEmpty()) {
            double avSum = 0;
            for (AvatarDamageRecord a : liveAvatars) {
                if (a.avatarId > 0) {
                    a.name = resolveAvatarName(a.avatarId);
                    GameAvatar owned = getPlayer().getAvatarById(a.avatarId);
                    if (owned != null) {
                        a.level = owned.getLevel();
                        a.eidolon = owned.getRank();
                    }
                }
                avSum += a.totalDamage;
                r.avatars.add(a);
            }
            double denom = Math.max(liveTotal, avSum);
            r.avatars.sort(Comparator.comparingDouble((AvatarDamageRecord x) -> x.totalDamage).reversed());
            for (AvatarDamageRecord a : r.avatars) {
                a.sharePercent = denom > 0 ? (a.totalDamage * 100.0 / denom) : 0.0;
            }
            liveTotal = denom;
        }
        r.rounds.clear();
        if (rounds != null) r.rounds.addAll(rounds);
        r.roundsElapsed = Math.max(1, Math.max(roundsElapsed, r.rounds.size()));
        r.totalActionValue = Math.max(r.totalActionValue, totalAv);
        r.totalDamage = liveTotal;
        r.dmgPerRound = r.totalDamage / Math.max(1, r.roundsElapsed);
        r.dpav = r.totalActionValue > 0 ? (r.totalDamage / r.totalActionValue) : 0.0;

        data.lastReport = r;
        getPlayer().save();
        LunarCore.getLogger().info("[CombatAnalytics] Stored live fallback report uid={} totalDmg={} rounds={} av={} avatars={}",
                getPlayer().getUid(), Math.round(r.totalDamage), r.roundsElapsed, String.format(Locale.US, "%.1f", r.totalActionValue), r.avatars.size());
        syncTabletNow(data.tabletAutoOpen);
    }

    public synchronized void recordLiveRoundTelemetry(List<RoundDamageRecord> rounds) {
        pendingLiveRounds.clear();
        if (rounds != null) {
            pendingLiveRounds.addAll(rounds);
        }
        if (data.lastReport != null && data.lastReport.rounds.isEmpty() && !pendingLiveRounds.isEmpty()) {
            data.lastReport.rounds.addAll(pendingLiveRounds);
            if (data.lastReport.roundsElapsed <= 0) {
                data.lastReport.roundsElapsed = pendingLiveRounds.size();
                data.lastReport.dmgPerRound = data.lastReport.totalDamage / Math.max(1, data.lastReport.roundsElapsed);
            }
            getPlayer().save();
        }
    }

    /** Called by BattleService right before a Battle starts. Applies sandbox rules ONLY for CustomBattleStage (/sim). */
    public synchronized void onBattleStart(Battle battle) {
        if (battle == null) return;
        pendingLiveRounds.clear();
        activeSandboxBattleId = -1;
        activeBattleConfig = null;

        boolean isSandbox = (battle.getStage() instanceof CustomBattleStage);
        if (isSandbox) {
            CombatSandboxConfig snap = sandboxConfig.copy();
            activeSandboxBattleId = battle.getId();
            activeBattleConfig = snap;
            if (snap.roundsLimit > 0) {
                battle.setRoundsLimit(snap.roundsLimit);
            }
            if (snap.level > 0) {
                battle.setCustomLevel(snap.level);
            }
        }

        // Send lightweight battle context AFTER the battle entry packet has been flushed (350ms delay)
        // so we never interfere with PacketSceneCastSkillScRsp or the battle transition.
        final var session = getPlayer().getSession();
        final boolean monitorEnabled = data.hudEnabled;
        final CombatSandboxConfig cfgSnap = activeBattleConfig;
        if (session != null) {
            DELAY_EXECUTOR.schedule(() -> {
                try {
                    if (session.getState() == SessionState.ACTIVE && session.getPlayer() == getPlayer()) {
                        ClientLuaCombat.sendBattleContext(session, getPlayer(), monitorEnabled, cfgSnap);
                    }
                } catch (Exception ignored) {}
            }, 150L, TimeUnit.MILLISECONDS);
        }
    }

    /** Called by HandlerPVEBattleResultCsReq after battle finishes. Extracts full turn-based stats and persists lastReport. */
    public synchronized CombatReport onBattleFinished(Battle battle, BattleEndStatus endStatus, byte[] rawPveResultBytes) {
        return onBattleFinished(battle, endStatus, rawPveResultBytes, false);
    }

    /** Called by HandlerPVEBattleResultCsReq or HandlerQuitBattleCsReq (when retreating from Infinite-HP sandbag battles). */
    public synchronized CombatReport onBattleFinished(Battle battle, BattleEndStatus endStatus, byte[] rawBytes, boolean isQuitPacket) {
        if (battle == null) return null;
        var extracted = isQuitPacket
                ? BattleStatisticsExtractor.extractFromQuitBattle(rawBytes)
                : BattleStatisticsExtractor.extractFromPveBattleResult(rawBytes);
        CombatReport report = new CombatReport();
        report.timestampMs = System.currentTimeMillis();
        report.endStatus = endStatus != null ? endStatus.name().replace("BATTLE_END_", "") : "END";
        report.stageId = battle.getStage() != null ? battle.getStage().getId() : 0;
        report.roundsLimit = battle.getRoundsLimit();
        report.totalTurns = extracted.totalTurns();
        report.costTimeSec = Math.max(0.1, extracted.costTimeSec());
        report.totalActionValue = extracted.totalActionValue();

        CombatSandboxConfig usedSandbox = (battle.getId() == activeSandboxBattleId) ? activeBattleConfig : null;
        if (usedSandbox != null) {
            report.scenarioSummary = usedSandbox.describe();
            if (report.roundsLimit <= 0) report.roundsLimit = usedSandbox.roundsLimit;
        } else {
            int count = 0;
            for (var w : battle.getWaves()) count += w.getMonsters().size();
            report.scenarioSummary = "Stage " + report.stageId + " (" + battle.getWaves().size() + "W / 敵" + count + "体)";
        }

        var lineup = battle.getLineup() != null
                ? battle.getLineup()
                : (getPlayer().getLineupManager() != null ? getPlayer().getCurrentLineup() : null);
        if (lineup != null) {
            for (int avId : lineup.getAvatars()) {
                GameAvatar av = getPlayer().getAvatarById(avId);
                if (av == null) continue;
                int lcId = av.getEquipment() != null ? av.getEquipment().getItemId() : 0;
                report.team.add(new TeamMemberSnapshot(avId, resolveAvatarName(avId), av.getLevel(), av.getRank(), lcId));
            }
        }

        double totalDamage = 0.0;
        for (var avStat : extracted.avatars()) {
            AvatarDamageRecord rec = new AvatarDamageRecord();
            rec.avatarId = avStat.avatarId();
            rec.name = resolveAvatarName(avStat.avatarId());
            GameAvatar owned = getPlayer().getAvatarById(avStat.avatarId());
            rec.level = avStat.level() > 0 ? avStat.level() : (owned != null ? owned.getLevel() : 80);
            rec.eidolon = owned != null ? owned.getRank() : 0;
            rec.totalDamage = avStat.totalDamage();
            rec.dps = rec.totalDamage / report.costTimeSec;
            rec.totalBreakDamage = avStat.totalBreakDamage();
            rec.totalHeal = avStat.totalHeal();
            rec.totalShield = avStat.totalShield();
            rec.totalDamageTaken = avStat.totalDamageTaken();
            rec.damageBySkillType.putAll(avStat.attackTypeDamage());
            rec.maxHitBySkillType.putAll(avStat.attackTypeMaxDamage());
            rec.skillUseCounts.putAll(avStat.skillUseCounts());
            totalDamage += rec.totalDamage;
            report.avatars.add(rec);
        }
        report.avatars.sort(Comparator.comparingDouble((AvatarDamageRecord a) -> a.totalDamage).reversed());
        for (AvatarDamageRecord rec : report.avatars) {
            rec.sharePercent = totalDamage > 0 ? (rec.totalDamage * 100.0 / totalDamage) : 0.0;
        }

        if (!pendingLiveRounds.isEmpty()) {
            report.rounds.addAll(pendingLiveRounds);
            pendingLiveRounds.clear();
        }
        int roundsElapsed = Math.max(extracted.roundsElapsed(), report.rounds.size());
        if (roundsElapsed <= 0 && report.totalActionValue > 0) {
            roundsElapsed = report.totalActionValue <= 150.0 ? 1 : (1 + (int) Math.ceil((report.totalActionValue - 150.0) / 100.0));
        }
        if (roundsElapsed <= 0) roundsElapsed = 1;

        report.roundsElapsed = roundsElapsed;
        report.totalDamage = totalDamage;
        report.dps = totalDamage / report.costTimeSec;
        report.dpav = report.totalActionValue > 0 ? (totalDamage / report.totalActionValue) : 0.0;
        report.dmgPerRound = totalDamage / Math.max(1, roundsElapsed);

        data.lastReport = report;
        getPlayer().save();
        LunarCore.getLogger().info("[CombatAnalytics] Battle finished uid={} end={} bytes={} totalDmg={} rounds={} av={} avatars={}",
                getPlayer().getUid(), report.endStatus, rawBytes != null ? rawBytes.length : 0,
                Math.round(report.totalDamage), report.roundsElapsed,
                String.format(Locale.US, "%.1f", report.totalActionValue), report.avatars.size());

        activeSandboxBattleId = -1;
        activeBattleConfig = null;

        if (usedSandbox != null && usedSandbox.autoRespawn && getPlayer().getScene() != null) {
            spawnSandboxDummy(false);
        }

        return report;
    }

    /** Safely teleports player to a verified combat arena with valid start anchor and monster slots, then auto-spawns dummy. */
    public synchronized String teleportToArena(boolean spawnDummyAfter) {
        Player player = getPlayer();
        int chosenPlane = 0;
        int chosenFloor = 0;
        int chosenEntry = 0;
        AnchorInfo chosenAnchor = null;

        for (int[] cand : ARENA_CANDIDATES) {
            int pId = cand[0], fId = cand[1], eId = cand[2];
            MazePlaneExcel plane = GameData.getMazePlaneExcelMap().get(pId);
            if (plane == null) continue;
            FloorInfo floor = GameData.getFloorInfo(pId, fId);
            if (floor == null) continue;
            AnchorInfo anchor = floor.getStartAnchorInfo();
            if (anchor == null || anchor.getPos() == null) continue;
            if (findNonFarmMonsterSlot(floor) == null) continue;
            chosenPlane = pId;
            chosenFloor = fId;
            chosenEntry = eId;
            chosenAnchor = anchor;
            break;
        }

        if (chosenAnchor == null) {
            return "検証アリーナ用の戦闘マップが見つかりませんでした。通常の戦闘可能エリアで `/sim spawn` を使用してください。";
        }

        Position pos = chosenAnchor.getPos().clone();
        Position rot = chosenAnchor.getRot() != null ? chosenAnchor.getRot().clone() : new Position(0, 0, 0);
        boolean ok = player.loadScene(chosenPlane, chosenFloor, chosenEntry, pos, rot, true);
        if (!ok) {
            return "検証アリーナ（Plane " + chosenPlane + "）への移動に失敗しました。";
        }

        if (spawnDummyAfter) {
            final int targetPlane = chosenPlane;
            final int targetFloor = chosenFloor;
            DELAY_EXECUTOR.schedule(() -> {
                try {
                    if (player.getSession() != null
                            && player.getSession().getState() == SessionState.ACTIVE
                            && player.getScene() != null
                            && player.getScene().getPlaneId() == targetPlane
                            && player.getScene().getFloorId() == targetFloor) {
                        spawnSandboxDummy(false);
                    }
                } catch (Exception ignored) {}
            }, 1500L, TimeUnit.MILLISECONDS);
        }
        return null;
    }

    /** Picks a verified clean vanilla StageID (zero SubLevelGraphs, zero StageAbilityConfig, zero _CreateBattleEvent). */
    public static int resolveCleanSandboxStageId() {
        if (GameData.getStageExcelMap().containsKey(CLEAN_SANDBOX_STAGE_PRIMARY)) {
            return CLEAN_SANDBOX_STAGE_PRIMARY;
        }
        if (GameData.getStageExcelMap().containsKey(CLEAN_SANDBOX_STAGE_FALLBACK)) {
            return CLEAN_SANDBOX_STAGE_FALLBACK;
        }
        return GameData.getStageExcelMap().keySet().intIterator().nextInt();
    }

    private static MonsterSlot findNonFarmMonsterSlot(FloorInfo floor) {
        if (floor == null || floor.getGroups() == null) return null;
        for (var group : floor.getGroups().values()) {
            if (group.getMonsterList() == null || group.getMonsterList().isEmpty()) continue;
            for (var m : group.getMonsterList()) {
                if (m.getFarmElementID() == 0) {
                    return new MonsterSlot(group, m);
                }
            }
        }
        return null;
    }

    private record MonsterSlot(GroupInfo group, MonsterInfo monster) {}

    /** Spawns an attackable custom Sandbox Dummy mob right in front of the player. */
    public synchronized String spawnSandboxDummy(boolean notifyError) {
        Player player = getPlayer();
        if (player.getScene() == null || player.getScene().getFloorInfo() == null) {
            return notifyError ? "現在のシーンが読み込まれていません。" : null;
        }
        int baseStageId = resolveCleanSandboxStageId();
        CustomBattleStage stage = new CustomBattleStage(baseStageId);
        for (int w = 0; w < sandboxConfig.waves.size(); w++) {
            List<Integer> wave = sandboxConfig.waves.get(w);
            for (int i = 0; i < wave.size(); i++) {
                int mid = wave.get(i);
                if (!GameData.getMonsterExcelMap().containsKey(mid)) {
                    mid = CombatSandboxConfig.DEFAULT_DUMMY_MONSTER_ID;
                }
                stage.addMonster(mid, w > 0 && i == 0);
            }
        }
        if (stage.getMonsterWaves().isEmpty()) {
            stage.addMonster(CombatSandboxConfig.DEFAULT_DUMMY_MONSTER_ID, false);
        }

        MonsterSlot slot = findNonFarmMonsterSlot(player.getScene().getFloorInfo());
        if (slot == null) {
            return notifyError
                    ? "この安全エリアにはモンスター配置枠がありません。`/sim arena` で検証アリーナへ移動してから召喚してください。"
                    : null;
        }

        int npcId = 1002010;
        NpcMonsterExcel npcExcel = GameData.getNpcMonsterExcelMap().get(npcId);
        if (npcExcel == null) {
            npcExcel = GameData.getNpcMonsterExcelMap().values().iterator().next();
        }

        Position pos = player.getPos().clone();
        double yawRad = Math.toRadians((player.getRot() != null ? player.getRot().getY() : 0) / 1000.0);
        pos.setX(pos.getX() + (int) Math.round(Math.sin(yawRad) * 2500));
        pos.setZ(pos.getZ() + (int) Math.round(Math.cos(yawRad) * 2500));

        EntityMonster dummy = new EntityMonster(player.getScene(), npcExcel, slot.group(), slot.monster());
        dummy.getPos().set(pos);
        // Keep eventId = 0 so no random floor/story battle events get injected; CustomBattleStage drives the fight cleanly.
        dummy.setEventId(0);
        dummy.setCustomStage(stage);
        dummy.setCustomLevel(Math.max(1, Math.min(95, sandboxConfig.level)));
        player.getScene().addEntity(dummy, true);

        sandboxConfig.armed = true;
        return null;
    }

    // ==================== 5-Slot Persistent Team Benchmark Storage ====================

    public synchronized boolean saveSlot(int slot, String customLabel) {
        if (slot < 1 || slot > CombatAnalyticsData.MAX_SLOTS) return false;
        if (data.lastReport == null) return false;
        String label = (customLabel != null && !customLabel.isBlank())
                ? customLabel.trim()
                : buildDefaultLabel(data.lastReport);
        data.savedSlots.put(slot, data.lastReport.deepCopy(label));
        getPlayer().save();
        syncTabletNow(false);
        return true;
    }

    public synchronized CombatReport getSlot(int slot) {
        return data.savedSlots.get(slot);
    }

    public synchronized boolean deleteSlot(int slot) {
        if (data.savedSlots.remove(slot) != null) {
            getPlayer().save();
            syncTabletNow(false);
            return true;
        }
        return false;
    }

    public synchronized Map<Integer, CombatReport> getAllSlots() {
        return new LinkedHashMap<>(data.savedSlots);
    }

    private static String buildDefaultLabel(CombatReport r) {
        if (!r.avatars.isEmpty()) {
            return r.avatars.get(0).name + "軸 (" + r.roundsElapsed + "R)";
        }
        return "編成記録 (" + r.roundsElapsed + "R)";
    }

    // ==================== Turn-Based Japanese Report Formatters ====================

    public static String formatCompactSummary(CombatReport r) {
        if (r == null) return "直近の戦闘レポートはまだありません。";
        StringBuilder sb = new StringBuilder();
        sb.append("【戦闘解析完了】").append(r.scenarioSummary).append("\n");
        sb.append(String.format(Locale.US,
                "・総ダメージ: %,.0f | 経過: %dR | 消費AV: %.1f | R平均: %,.0f/R%s\n",
                r.totalDamage, r.roundsElapsed, r.totalActionValue, r.dmgPerRound,
                r.dpav > 0 ? String.format(Locale.US, " | DPAV: %,.0f", r.dpav) : ""));
        for (AvatarDamageRecord a : r.avatars) {
            sb.append(String.format(Locale.US, "・%s (E%d): %,.0f (%.1f%%)",
                    a.name, a.eidolon, a.totalDamage, a.sharePercent));
            if (!a.damageBySkillType.isEmpty()) {
                sb.append(" [");
                int i = 0;
                for (var e : a.damageBySkillType.entrySet().stream()
                        .sorted((x, y) -> Double.compare(y.getValue(), x.getValue())).toList()) {
                    if (i >= 3) break;
                    if (i++ > 0) sb.append(" / ");
                    double pct = a.totalDamage > 0 ? (e.getValue() * 100.0 / a.totalDamage) : 0;
                    sb.append(String.format(Locale.US, "%s:%.0f%%", e.getKey(), pct));
                }
                sb.append("]");
            }
            sb.append("\n");
        }
        sb.append("※タブレット表示: F12 または /dps ｜ 5編成保存: /dps save 1 編成名");
        return sb.toString().trim();
    }

    public static String formatDetailedReport(String title, CombatReport r) {
        if (r == null) return "該当するレポートがありません。";
        StringBuilder sb = new StringBuilder();
        sb.append("【").append(title).append("】");
        if (!r.label.isEmpty()) sb.append(" ").append(r.label);
        sb.append("\n");
        sb.append("・条件: ").append(r.scenarioSummary).append(" [結果:").append(r.endStatus).append("]\n");
        if (!r.team.isEmpty()) {
            sb.append("・編成: ");
            for (int i = 0; i < r.team.size(); i++) {
                if (i > 0) sb.append(" / ");
                var m = r.team.get(i);
                sb.append(m.name).append(" Lv").append(m.level).append(" E").append(m.eidolon);
            }
            sb.append("\n");
        }
        sb.append(String.format(Locale.US,
                "・総ダメージ: %,.0f | 経過: %dR | 消費AV: %.1f\n・ラウンド平均: %,.0f/R | DPAV: %,.0f\n",
                r.totalDamage, r.roundsElapsed, r.totalActionValue, r.dmgPerRound, r.dpav));

        if (!r.rounds.isEmpty()) {
            sb.append("【ラウンド別ダメージ】\n");
            for (RoundDamageRecord rd : r.rounds) {
                sb.append(String.format(Locale.US, "  R%d: %,.0f", rd.roundIndex, rd.roundDamage));
                if (rd.roundAv > 0) sb.append(String.format(Locale.US, " (AV %.1f)", rd.roundAv));
                sb.append("\n");
            }
        }

        sb.append("【キャラ別・スキル別内訳】\n");
        for (AvatarDamageRecord a : r.avatars) {
            sb.append(String.format(Locale.US, "・%s (E%d): %,.0f (%.1f%%)\n",
                    a.name, a.eidolon, a.totalDamage, a.sharePercent));
            if (!a.damageBySkillType.isEmpty()) {
                sb.append("   ");
                int i = 0;
                for (var e : a.damageBySkillType.entrySet().stream()
                        .sorted((x, y) -> Double.compare(y.getValue(), x.getValue())).toList()) {
                    if (i++ > 0) sb.append(" | ");
                    double pct = a.totalDamage > 0 ? (e.getValue() * 100.0 / a.totalDamage) : 0;
                    sb.append(String.format(Locale.US, "%s:%,.0f(%.1f%%)", e.getKey(), e.getValue(), pct));
                }
                sb.append("\n");
            }
        }
        return sb.toString().trim();
    }

    public static String formatComparison(int slotA, CombatReport a, int slotB, CombatReport b) {
        if (a == null || b == null) return "比較するスロットが見つかりません。`/dps list` で確認してください。";
        double dmgDiff = b.totalDamage - a.totalDamage;
        double dmgRatio = a.totalDamage > 0 ? (b.totalDamage * 100.0 / a.totalDamage) : 0;
        double rDiff = b.dmgPerRound - a.dmgPerRound;
        double dpavDiff = b.dpav - a.dpav;

        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "【編成比較】#%d %s vs #%d %s\n", slotA, a.label, slotB, b.label));
        sb.append(String.format(Locale.US, "・総ダメージ: %,.0f vs %,.0f (差 %+,.0f / %.1f%%)\n",
                a.totalDamage, b.totalDamage, dmgDiff, dmgRatio));
        sb.append(String.format(Locale.US, "・ラウンド平均: %,.0f/R vs %,.0f/R (差 %+,.0f/R)\n",
                a.dmgPerRound, b.dmgPerRound, rDiff));
        sb.append(String.format(Locale.US, "・DPAV: %,.0f vs %,.0f (差 %+,.0f)\n",
                a.dpav, b.dpav, dpavDiff));
        sb.append(String.format(Locale.US, "・経過R/AV: %dR(AV %.1f) vs %dR(AV %.1f)",
                a.roundsElapsed, a.totalActionValue, b.roundsElapsed, b.totalActionValue));
        return sb.toString();
    }

    public static String resolveAvatarName(int avatarId) {
        AvatarExcel av = GameData.getAvatarExcelMap().get(avatarId);
        if (av == null) return "ID:" + avatarId;
        Map<String, String> jp = getJpTextMap();
        String name = jp.get(Long.toUnsignedString(av.getAvatarName()));
        if (name == null) name = jp.get(Long.toString(av.getAvatarName()));
        if (name != null && !name.isBlank()) return name;
        return av.getNameKey() != null && !av.getNameKey().isBlank() ? av.getNameKey() : "ID:" + avatarId;
    }

    private static Map<String, String> getJpTextMap() {
        Map<String, String> cached = jpTextMapCache;
        if (cached != null) return cached;
        try {
            String path = LunarCore.getConfig().getResourceDir() + "/TextMap/TextMapJP.json";
            Map<String, String> loaded = JsonUtils.loadTextMap(path);
            jpTextMapCache = loaded != null ? loaded : Map.of();
        } catch (Exception ignored) {
            jpTextMapCache = Map.of();
        }
        return jpTextMapCache;
    }
}
