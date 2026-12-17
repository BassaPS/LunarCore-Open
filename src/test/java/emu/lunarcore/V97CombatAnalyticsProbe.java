package emu.lunarcore;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.reflections.Reflections;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.data.ResourceLoader;
import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.battle.CustomBattleStage;
import emu.lunarcore.game.combat.BattleStatisticsExtractor;
import emu.lunarcore.game.combat.CombatAnalyticsData;
import emu.lunarcore.game.combat.CombatAnalyticsData.RoundDamageRecord;
import emu.lunarcore.game.combat.CombatAnalyticsManager;
import emu.lunarcore.game.combat.CombatSandboxConfig;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus;
import emu.lunarcore.server.game.ClientLuaCombat;
import emu.lunarcore.server.game.ClientLuaToolkit;
import us.hebi.quickbuf.ProtoSink;

/**
 * Automated verification probe for V97 Combat Analytics (Real-time DPS/Enemy HUD,
 * /sim Custom Sandbox Battles, BattleStatisticsExtractor 4.7.54 wire decoder, and 5-slot DB storage).
 */
public final class V97CombatAnalyticsProbe {
    private static int checks = 0;

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAILED: " + msg);
        checks++;
    }

    public static void main(String[] args) throws Exception {
        var cfg = LunarCore.getConfig();
        cfg.resourceDir = System.getProperty("lunarcore.resources",
                "E:/privateserver/HSR-server/StarRail_4.7.dev/DUMP/Resources");
        ResourceLoader.loadAll();

        verifyCommandAliases();
        verifyLuaSizeAndLocals();
        verifySandboxConfigParsing();
        verifyBattleStatisticsWireExtractor();
        verifyFiveSlotPersistenceAndComparison();

        System.out.println("V97CombatAnalyticsProbe PASS checks=" + checks);
    }

    private static void verifyCommandAliases() {
        Reflections reflections = new Reflections("emu.lunarcore.command.commands");
        Set<Class<? extends CommandHandler>> classes = reflections.getSubTypesOf(CommandHandler.class);
        Set<String> newKeys = Set.of("sim", "sandbox", "dummy", "testbattle", "dps", "pad", "tablet", "gui", "cmd", "report", "meter", "parse", "combat");
        Map<String, String> seen = new HashMap<>();
        for (Class<? extends CommandHandler> cls : classes) {
            Command ann = cls.getAnnotation(Command.class);
            if (ann == null) continue;
            String lbl = ann.label().trim().toLowerCase(Locale.ROOT);
            if (newKeys.contains(lbl)) {
                check(seen.put(lbl, cls.getSimpleName()) == null, "Duplicate label " + lbl);
            } else {
                seen.putIfAbsent(lbl, cls.getSimpleName());
            }
            for (String a : ann.aliases()) {
                String al = a.trim().toLowerCase(Locale.ROOT);
                if (al.isEmpty()) continue;
                if (newKeys.contains(al)) {
                    check(seen.put(al, cls.getSimpleName()) == null, "Duplicate alias " + al);
                } else {
                    seen.putIfAbsent(al, cls.getSimpleName());
                }
            }
        }
        for (String k : newKeys) {
            check(seen.containsKey(k), "Command key registered: " + k);
        }
    }

    private static void verifyLuaSizeAndLocals() {
        String coreRaw = ClientLuaCombat.buildCombatCoreLua();
        String coreCompact = ClientLuaToolkit.compactLua(coreRaw);
        int coreBytes = coreCompact.getBytes(StandardCharsets.UTF_8).length;
        check(coreBytes > 2000 && coreBytes < ClientLuaToolkit.MAX_SAFE_SINGLE_PACKET_BYTES,
                "Combat Core Lua compacted size safe (" + coreBytes + " bytes < 32768)");

        String tabRaw = ClientLuaCombat.buildCombatTabletUiLua();
        String tabCompact = ClientLuaToolkit.compactLua(tabRaw);
        int tabBytes = tabCompact.getBytes(StandardCharsets.UTF_8).length;
        check(tabBytes > 3000 && tabBytes < ClientLuaToolkit.MAX_SAFE_SINGLE_PACKET_BYTES,
                "Combat Tablet UI Lua compacted size safe (" + tabBytes + " bytes < 32768)");

        String cmdRaw = ClientLuaCombat.buildCombatCommandGuiLua();
        String cmdCompact = ClientLuaToolkit.compactLua(cmdRaw);
        int cmdBytes = cmdCompact.getBytes(StandardCharsets.UTF_8).length;
        check(cmdBytes > 3000 && cmdBytes < ClientLuaToolkit.MAX_SAFE_SINGLE_PACKET_BYTES,
                "Combat Command GUI Lua compacted size safe (" + cmdBytes + " bytes < 32768)");

        // Check total `local ` declarations in each script stay well below Lua's 200-local cap
        for (String[] pair : new String[][]{{"Core", coreCompact}, {"Tablet", tabCompact}, {"CommandGui", cmdCompact}}) {
            Matcher m = Pattern.compile("\\blocal\\s+").matcher(pair[1]);
            int locals = 0;
            while (m.find()) locals++;
            check(locals < 170, pair[0] + " Lua local declarations safe (" + locals + " < 170)");
            // Guard against unescaped newline breaking a double-quoted Lua string literal
            for (String line : pair[1].split("\n")) {
                int quotes = 0;
                for (int i = 0; i < line.length(); i++) {
                    if (line.charAt(i) == '"' && (i == 0 || line.charAt(i - 1) != '\\')) quotes++;
                }
                check((quotes % 2) == 0, pair[0] + " Lua line has balanced quotes: " + line);
            }
        }

        check(coreCompact.contains("__BASSAPS_COMBAT_TICK"), "Hooks into global __BASSAPS_COMBAT_TICK");
        check(!coreCompact.contains("LIVE DPS METER"), "No real-time /s DPS meter panel");
        check(coreCompact.contains("TurnBasedAbilityComponent"), "Reads TurnBasedAbilityComponent");
        check(coreCompact.contains("CurrentStance"), "Reads exact toughness/stance");
        check(coreCompact.contains("ActionDelayDistance"), "Reads exact Action Value");
        check(coreCompact.contains("InitElementResistance"), "Applies custom sandbox resistances");
        check(coreCompact.contains("KeyCode.F11") && coreCompact.contains("KeyCode.F12"), "Binds F11 and F12 hotkeys");
        check(tabCompact.contains("__BASSAPS_COMBAT_TABLET"), "Creates post-battle interactive Tablet");
        check(tabCompact.contains("GraphicRaycaster"), "Tablet supports mouse clicking via GraphicRaycaster");
        check(coreCompact.contains("INF_POOL = 500000000") && coreCompact.contains("ChatContactFriend"),
                "Core includes FixPoint-safe Infinite-HP refill and direct ChatContactFriend command sender");
        check(coreCompact.contains("LockHPStrength.Hard") && coreCompact.contains("CHMCAGBDPJH.HGLIFJGHADE")
                && coreCompact.contains("FixPoint.Parse") && coreCompact.contains("DirectChangeHP")
                && coreCompact.contains("StackProperty"),
                "Core uses verified 4.7.54 LockHP(Hard), CHMCAGBDPJH struct, FixPoint.Parse, StackProperty, and DirectChangeHP");
        check(coreCompact.contains("RoundBannerPanel") && coreCompact.contains("avRound") && coreCompact.contains("設定ラウンド到達"),
                "Core includes Top-Center in-battle Round/Cycle Banner with exact 150/100 AV calculation");
        check(coreCompact.contains("/dps _live") && coreCompact.contains("snapshotAndUploadLiveBattle"),
                "Core includes silent /dps _live fallback upload for Retreat and Infinite-HP battles");
        check(coreCompact.contains("StatisticsComponent") && coreCompact.contains("GetCharacterStt")
                && coreCompact.contains("GetAvatarSttByAvatarId") && coreCompact.contains("GetServantStt")
                && coreCompact.contains("FNFFCPLHPGI") && coreCompact.contains("accumAvBase"),
                "Core reads HSR native StatisticsComponent (avatars + memosprites) and wave-safe cumulative AV");
        check(cmdCompact.contains("_renderTab4") && cmdCompact.contains("_renderTab5") && cmdCompact.contains("hp=inf"),
                "Command GUI includes Tab 4 (/sim builder with hp=inf) and Tab 5 (1-click commands)");
        check(CombatSandboxConfig.INFINITE_HP_POOL < 1_073_741_823L, "INFINITE_HP_POOL safely below FixPoint STANDARD_MAX_INTEGER");

        // Verify clean vanilla StageID exists in 4.7.54 StageConfig
        int stageId = CombatAnalyticsManager.resolveCleanSandboxStageId();
        check(stageId == CombatAnalyticsManager.CLEAN_SANDBOX_STAGE_PRIMARY,
                "Clean sandbox StageID resolved to 2011110 (actual=" + stageId + ")");
        check(emu.lunarcore.data.GameData.getStageExcelMap().containsKey(stageId),
                "Clean sandbox StageID exists in StageExcelMap");
    }

    private static void verifySandboxConfigParsing() {
        int mask = CombatSandboxConfig.parseWeaknessMask("ice,quantum,imaginary");
        check(mask == (CombatSandboxConfig.WEAK_ICE | CombatSandboxConfig.WEAK_QUANTUM | CombatSandboxConfig.WEAK_IMAGINARY),
                "Weakness bitmask parsed accurately");
        check(CombatSandboxConfig.parseWeaknessMask("all") == CombatSandboxConfig.WEAK_ALL, "All-weakness bitmask=127");
        check(CombatSandboxConfig.parseWeaknessMask("default") == -1, "Default weakness=-1");
        check("fire".equals(CombatSandboxConfig.normalizeElementKey("炎")), "JP element key normalized");
        check("all".equals(CombatSandboxConfig.normalizeElementKey("全")), "JP all element key normalized");

        CombatSandboxConfig cfg = new CombatSandboxConfig();
        cfg.hpOverride = 5_000_000L;
        cfg.roundsLimit = 5;
        cfg.weaknessMask = mask;
        cfg.resOverrides.put("all", 0.20);
        String desc = cfg.describe();
        check(desc.contains("5,000,000") && desc.contains("5R") && desc.contains("20%"), "Sandbox describe includes exact params");

        cfg.infiniteHp = true;
        check(cfg.describe().contains("HP:∞(無限)"), "Infinite HP described cleanly");
    }

    private static byte[] buildSyntheticPveBattleResult() throws IOException {
        // Encode AvatarBattleInfo #1 (Ellen 1514): Normal 100k, BPSkill 250k, Ultra 400k, Insert 150k -> total 900k
        byte[] av1 = encodeAvatarBattleInfo(1514, 80, 900_000.0,
                Map.of("Normal", 100_000.0, "BPSkill", 250_000.0, "Ultra", 400_000.0, "Insert", 150_000.0),
                Map.of("Normal", 2, "BPSkill", 4, "Ultra", 2));
        // Encode AvatarBattleInfo #2 (Astra 1515): BPSkill 60k, Ultra 40k -> total 100k
        byte[] av2 = encodeAvatarBattleInfo(1515, 80, 100_000.0,
                Map.of("BPSkill", 60_000.0, "Ultra", 40_000.0),
                Map.of("BPSkill", 3, "Ultra", 1));

        // Encode BattleStatistics
        var sttBaos = new ByteArrayOutputStream();
        var stt = ProtoSink.newInstance(sttBaos);
        stt.writeUInt32(1, 14);         // total_battle_turns
        stt.writeDouble(5, 350.0);      // total_delay_cumulate (AV)
        stt.writeDouble(6, 40.0);       // cost_time (sec)
        writeSub(stt, 7, av1);
        writeSub(stt, 7, av2);
        stt.writeUInt32(9, 3);          // round_cnt = 3
        stt.writeUInt32(11, 10);        // avatar_battle_turns
        stt.writeUInt32(12, 4);         // monster_battle_turns

        // Wrap in PVEBattleResultCsReq (field 3 = stt, field 11 = cost_time)
        var reqBaos = new ByteArrayOutputStream();
        var req = ProtoSink.newInstance(reqBaos);
        writeSub(req, 3, sttBaos.toByteArray());
        req.writeUInt32(11, 40);
        return reqBaos.toByteArray();
    }

    private static byte[] encodeAvatarBattleInfo(int id, int lv, double totalDmg,
                                                 Map<String, Double> atkDmg, Map<String, Integer> uses) throws IOException {
        var baos = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(baos);
        out.writeUInt32(2, id);
        out.writeUInt32(3, lv);
        out.writeDouble(10, totalDmg);
        for (var e : atkDmg.entrySet()) {
            var sub = new ByteArrayOutputStream();
            var so = ProtoSink.newInstance(sub);
            so.writeString(1, e.getKey());
            so.writeDouble(2, e.getValue());
            writeSub(out, 18, sub.toByteArray());
        }
        for (var e : uses.entrySet()) {
            var sub = new ByteArrayOutputStream();
            var so = ProtoSink.newInstance(sub);
            so.writeString(2, e.getKey());
            so.writeUInt32(4, e.getValue());
            writeSub(out, 21, sub.toByteArray());
        }
        return baos.toByteArray();
    }

    private static void writeSub(ProtoSink out, int field, byte[] child) throws IOException {
        out.writeUInt32NoTag((field << 3) | 2);
        out.writeUInt32NoTag(child.length);
        out.writeRawBytes(child);
    }

    private static void verifyBattleStatisticsWireExtractor() throws IOException {
        byte[] wire = buildSyntheticPveBattleResult();
        var ex = BattleStatisticsExtractor.extractFromPveBattleResult(wire);
        check(ex.roundsElapsed() == 3, "Extracted rounds=3");
        check(Math.abs(ex.costTimeSec() - 40.0) < 0.01, "Extracted costTime=40s");
        check(Math.abs(ex.totalActionValue() - 350.0) < 0.01, "Extracted totalAV=350");
        check(ex.avatars().size() == 2, "Extracted 2 avatars");
        var a1 = ex.avatars().get(0);
        check(a1.avatarId() == 1514 && Math.abs(a1.totalDamage() - 900_000.0) < 0.1, "Avatar 1514 totalDmg=900000");
        check(Math.abs(a1.attackTypeDamage().get("必殺技") - 400_000.0) < 0.1, "Ultra damage localized & extracted");
        check(Math.abs(a1.attackTypeDamage().get("スキル") - 250_000.0) < 0.1, "BPSkill damage localized & extracted");
        check(Math.abs(a1.attackTypeDamage().get("追加攻撃") - 150_000.0) < 0.1, "Insert damage localized & extracted");
        check(a1.skillUseCounts().get("スキル") == 4, "Skill use count extracted");

        // Verify QuitBattleCsReq (field 13 = stt) extraction for Infinite-HP retreats
        var sttInner = new ByteArrayOutputStream();
        var sttSink = ProtoSink.newInstance(sttInner);
        byte[] av1 = encodeAvatarBattleInfo(1514, 80, 12_345_678.0, Map.of("Ultra", 12_345_678.0), Map.of("Ultra", 5));
        sttSink.writeDouble(5, 450.0);
        writeSub(sttSink, 7, av1);
        sttSink.writeUInt32(9, 4);
        var quitBaos = new ByteArrayOutputStream();
        var quitSink = ProtoSink.newInstance(quitBaos);
        quitSink.writeUInt32(2, 0);
        writeSub(quitSink, 13, sttInner.toByteArray());
        var qEx = BattleStatisticsExtractor.extractFromQuitBattle(quitBaos.toByteArray());
        check(qEx.roundsElapsed() == 4 && Math.abs(qEx.totalActionValue() - 450.0) < 0.1
                && qEx.avatars().size() == 1 && Math.abs(qEx.avatars().get(0).totalDamage() - 12_345_678.0) < 1.0,
                "QuitBattleCsReq field 13 BattleStatistics extracted accurately");
    }

    private static void verifyFiveSlotPersistenceAndComparison() throws IOException {
        int[] saveCount = {0};
        Player p = new Player() {
            @Override public void save() { saveCount[0]++; }
            @Override public void sendPacket(emu.lunarcore.server.packet.BasePacket packet) {}
        };
        CombatAnalyticsManager mgr = p.getCombatAnalyticsManager();
        CustomBattleStage stage = new CustomBattleStage(2010101);
        stage.addMonster(2004010, false);
        Battle battle = new Battle(p, null, stage);

        // Record live round breakdown before battle ends
        mgr.recordLiveRoundTelemetry(List.of(
                new RoundDamageRecord(1, 300_000, 150.0),
                new RoundDamageRecord(2, 420_000, 100.0),
                new RoundDamageRecord(3, 280_000, 100.0)
        ));

        byte[] wire = buildSyntheticPveBattleResult();
        var report = mgr.onBattleFinished(battle, BattleEndStatus.BATTLE_END_WIN, wire);
        check(report != null, "Report created on battle finish");
        check(Math.abs(report.totalDamage - 1_000_000.0) < 0.1, "Total damage = 1,000,000");
        check(Math.abs(report.dps - 25_000.0) < 0.1, "DPS = 25,000/s");
        check(report.rounds.size() == 3, "3 per-round records attached");
        check(Math.abs(report.avatars.get(0).sharePercent - 90.0) < 0.01, "Top avatar share = 90.0%");

        // Test 5-slot DB limits and isolation
        check(!mgr.saveSlot(0, "bad"), "Slot 0 rejected");
        check(!mgr.saveSlot(6, "bad"), "Slot 6 rejected");
        for (int s = 1; s <= CombatAnalyticsData.MAX_SLOTS; s++) {
            check(mgr.saveSlot(s, "編成" + s), "Save slot " + s);
        }
        check(mgr.getAllSlots().size() == 5, "All 5 slots stored");
        check(saveCount[0] >= 6, "player.save() invoked for persistence");

        // Modify slot 2 damage for comparison test
        mgr.getSlot(2).totalDamage = 1_250_000.0;
        mgr.getSlot(2).dps = 31_250.0;
        mgr.getSlot(2).dmgPerRound = 416_666.7;
        String cmp = CombatAnalyticsManager.formatComparison(1, mgr.getSlot(1), 2, mgr.getSlot(2));
        check(cmp.contains("125.0%") && cmp.contains("編成1") && cmp.contains("編成2") && !cmp.contains("/s"),
                "Turn-based comparison report formatted without /s DPS");

        String detail = CombatAnalyticsManager.formatDetailedReport("テスト", mgr.getSlot(1));
        check(detail.contains("R1: 300,000") && detail.contains("必殺技") && !detail.contains("/s"),
                "Detailed report shows rounds & skill breakdown without /s DPS");

        String compact = CombatAnalyticsManager.formatCompactSummary(mgr.getSlot(1));
        check(compact.contains("R平均") && compact.contains("F12") && !compact.contains("/s"),
                "Compact summary is turn-based and references F12 tablet");

        // Verify /sim arena candidate resolution (valid FloorInfo + StartAnchorInfo + non-farm monster slot)
        boolean foundArena = false;
        for (int[] cand : new int[][]{{20001, 20001001}, {20002, 20002001}, {20101, 20101001}}) {
            var fl = emu.lunarcore.data.GameData.getFloorInfo(cand[0], cand[1]);
            if (fl != null && fl.getStartAnchorInfo() != null && fl.getStartAnchorInfo().getPos() != null) {
                boolean hasMob = fl.getGroups().values().stream()
                        .anyMatch(g -> g.getMonsterList().stream().anyMatch(m -> m.getFarmElementID() == 0));
                if (hasMob) { foundArena = true; break; }
            }
        }
        check(foundArena, "/sim arena resolves a verified combat floor with anchor and non-farm monster slot");

        check(mgr.deleteSlot(5) && mgr.getSlot(5) == null && mgr.getAllSlots().size() == 4, "Delete slot 5 works");

        // Test live fallback telemetry when Retreat zeroes BattleStatistics
        mgr.getData().lastReport = null;
        var liveAv = new CombatAnalyticsData.AvatarDamageRecord();
        liveAv.avatarId = 1514;
        liveAv.totalDamage = 2_500_000.0;
        liveAv.damageBySkillType.put("必殺技", 1_500_000.0);
        liveAv.damageBySkillType.put("スキル", 1_000_000.0);
        mgr.recordLiveBattleTelemetry(3, 320.5, List.of(
                new RoundDamageRecord(1, 800_000, 145.0),
                new RoundDamageRecord(2, 900_000, 245.0),
                new RoundDamageRecord(3, 800_000, 320.5)
        ), List.of(liveAv));
        check(mgr.getData().lastReport != null && Math.abs(mgr.getData().lastReport.totalDamage - 2_500_000.0) < 1.0,
                "Live fallback telemetry populates lastReport when BattleStatistics has 0 damage");
        check(mgr.saveSlot(5, "無限HP検証") && mgr.getSlot(5) != null && mgr.getSlot(5).rounds.size() == 3,
                "Saving live fallback report into Slot 5 succeeds with 3 rounds");
    }
}
