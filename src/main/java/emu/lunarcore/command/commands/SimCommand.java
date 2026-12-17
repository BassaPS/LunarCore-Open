package emu.lunarcore.command.commands;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.combat.CombatAnalyticsManager;
import emu.lunarcore.game.combat.CombatSandboxConfig;
import emu.lunarcore.game.player.Player;

@Command(
        label = "sim",
        aliases = {"sandbox", "dummy", "testbattle"},
        permission = "player.sim",
        requireTarget = true,
        desc = "/sim [info | arena | spawn | reset | off | key=val...] - カスタム敵（数/配置/Lv/HP/耐性/弱点/速度/靭性/R制限）で検証バトル"
)
public class SimCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }
        CombatAnalyticsManager mgr = target.getCombatAnalyticsManager();
        CombatSandboxConfig cfg = mgr.getSandboxConfig();

        String raw = args.getRaw();
        String trimmed = raw != null ? raw.trim() : "";
        String[] tokens = trimmed.isEmpty() ? new String[0] : trimmed.split("\\s+");

        // Strip leading command token if present
        List<String> params = new ArrayList<>();
        for (int i = 0; i < tokens.length; i++) {
            String t = tokens[i];
            if (i == 0 && (t.startsWith("/") || t.equalsIgnoreCase("sim")
                    || t.equalsIgnoreCase("sandbox") || t.equalsIgnoreCase("dummy") || t.equalsIgnoreCase("testbattle"))) {
                continue;
            }
            if (t.startsWith("@")) continue;
            params.add(t);
        }

        if (params.isEmpty()) {
            showInfo(args, cfg);
            return;
        }

        String first = params.get(0).toLowerCase(Locale.ROOT);
        if (params.size() == 1) {
            switch (first) {
                case "info", "status" -> { showInfo(args, cfg); return; }
                case "help", "?" -> { showHelp(args); return; }
                case "off", "clear", "cancel" -> {
                    cfg.armed = false;
                    args.sendMessage("検証バトルのカスタム設定適用をOFFにしました。");
                    return;
                }
                case "reset" -> {
                    CombatSandboxConfig fresh = new CombatSandboxConfig();
                    copyInto(fresh, cfg);
                    args.sendMessage("検証バトル設定を初期値にリセットしました。\n" + cfg.describe());
                    return;
                }
                case "gui", "ui", "pad" -> {
                    mgr.openTablet(4);
                    args.sendMessage("検証エネミー作成GUIタブを開きました（∞ 無限HPや耐性・弱点・数をボタンで設定できます）。");
                    return;
                }
                case "inf", "infinite", "immortal", "無限" -> {
                    cfg.infiniteHp = true;
                    cfg.hpOverride = 0;
                    cfg.hpMultiplier = 1.0;
                    cfg.atkMultiplier = 0.0;
                    mgr.syncTabletNow(false);
                    String err = mgr.spawnSandboxDummy(true);
                    if (err != null) args.sendMessage("無限HPカカシ設定を有効化しました:\n" + cfg.describe() + "\n" + err);
                    else args.sendMessage("無限HPサンドバッグエネミーを召喚しました！好きなだけ殴って、撤退またはR上限終了でタブレットに全結果が表示されます。\n" + cfg.describe());
                    return;
                }
                case "spawn", "go", "start" -> {
                    String err = mgr.spawnSandboxDummy(true);
                    if (err != null) args.sendMessage(err);
                    else args.sendMessage("目の前に検証エネミーを召喚しました！攻撃するとカスタム設定で戦闘開始します。\n" + cfg.describe());
                    return;
                }
                case "arena" -> {
                    String err = mgr.teleportToArena(true);
                    if (err != null) {
                        args.sendMessage(err);
                    } else {
                        mgr.syncTabletNow(false);
                        args.sendMessage("検証アリーナへ移動しました！到着後に目の前へ検証エネミーを自動召喚します（出なければ `/sim spawn`）。\n" + cfg.describe());
                    }
                    return;
                }
                case "presets", "list" -> {
                    args.sendMessage("【検証エネミープリセット一覧】\n"
                            + "dummy(近衛兵), elite(円幕), boss/kafka(カフカ), cocolia(カカリア), svarog(スヴァローグ), "
                            + "deer(玄鹿), hoolay(呼雷), argenti(アルジェンティ), meme(怒りの抜け殻), nikador(蛮神), flame(フレイムスティーラー), zandar(ザンダー)\n"
                            + "例: /sim enemy=kafka count=3 lv=90 hp=5000000 rounds=5 res=20 weak=ice,quantum");
                    return;
                }
                default -> {}
            }
        }

        boolean shouldArena = false;
        boolean shouldSpawn = true;
        int requestedCount = -1;
        int baseMonsterForCount = -1;

        for (String tok : params) {
            String low = tok.toLowerCase(Locale.ROOT);
            if (low.equals("arena")) { shouldArena = true; continue; }
            if (low.equals("inf") || low.equals("infinite") || low.equals("immortal") || low.equals("無限")) {
                cfg.infiniteHp = true;
                cfg.hpOverride = 0;
                cfg.hpMultiplier = 1.0;
                continue;
            }
            if (low.equals("nospawn") || low.equals("config")) { shouldSpawn = false; continue; }
            if (low.equals("spawn") || low.equals("go") || low.equals("start")) { shouldSpawn = true; continue; }
            if (low.equals("respawn=off") || low.equals("respawn=false")) { cfg.autoRespawn = false; continue; }
            if (low.equals("respawn=on") || low.equals("respawn=true")) { cfg.autoRespawn = true; continue; }

            int eq = tok.indexOf('=');
            if (eq <= 0) {
                // Allow shorthand preset name like `/sim hoolay`
                Integer presetId = CombatSandboxConfig.PRESET_MONSTERS.get(low);
                if (presetId != null) {
                    cfg.presetName = low;
                    baseMonsterForCount = presetId;
                    cfg.waves = new ArrayList<>(List.of(new ArrayList<>(List.of(presetId))));
                }
                continue;
            }
            String k = tok.substring(0, eq).trim().toLowerCase(Locale.ROOT);
            String v = tok.substring(eq + 1).trim();

            switch (k) {
                case "enemy", "mob", "mobs", "id", "wave", "waves" -> {
                    List<List<Integer>> parsedWaves = parseEnemyWaves(v);
                    if (!parsedWaves.isEmpty()) {
                        cfg.waves = parsedWaves;
                        cfg.presetName = v;
                        baseMonsterForCount = parsedWaves.get(0).get(0);
                    }
                }
                case "count", "num", "n" -> {
                    Integer c = parseIntSafe(v);
                    if (c != null) requestedCount = Math.max(1, Math.min(5, c));
                }
                case "lv", "level" -> {
                    Integer lv = parseIntSafe(v);
                    if (lv != null) cfg.level = Math.max(1, Math.min(95, lv));
                }
                case "rounds", "round", "r" -> {
                    Integer r = parseIntSafe(v);
                    if (r != null) cfg.roundsLimit = Math.max(0, Math.min(99, r));
                }
                case "hp" -> {
                    String vl = v.trim().toLowerCase(Locale.ROOT);
                    if (vl.equals("inf") || vl.equals("infinite") || vl.equals("immortal") || vl.equals("max") || vl.equals("無限") || vl.equals("∞")) {
                        cfg.infiniteHp = true;
                        cfg.hpOverride = 0;
                        cfg.hpMultiplier = 1.0;
                    } else {
                        Double val = parseNumberWithSuffix(v);
                        if (val != null) {
                            cfg.infiniteHp = false;
                            if (val <= 0) {
                                cfg.hpOverride = 0;
                                cfg.hpMultiplier = 1.0;
                            } else if (val < 100.0) {
                                cfg.hpOverride = 0;
                                cfg.hpMultiplier = Math.max(0.05, Math.min(100.0, val));
                            } else {
                                cfg.hpOverride = Math.min(CombatSandboxConfig.MAX_SAFE_HP_OVERRIDE, Math.round(val));
                            }
                        }
                    }
                }
                case "hpx", "hpmul" -> {
                    Double mul = parseDoubleSafe(v);
                    if (mul != null && mul > 0) {
                        cfg.infiniteHp = false;
                        cfg.hpOverride = 0;
                        cfg.hpMultiplier = Math.max(0.05, Math.min(100.0, mul));
                    }
                }
                case "atk", "atkx" -> {
                    Double mul = parseDoubleSafe(v);
                    if (mul != null) cfg.atkMultiplier = Math.max(0.0, Math.min(20.0, mul));
                }
                case "def" -> {
                    Double d = parseDoubleSafe(v);
                    if (d != null) cfg.defOverride = Math.max(-1.0, Math.min(50000.0, d));
                }
                case "spd", "speed" -> {
                    Double s = parseDoubleSafe(v);
                    if (s != null) cfg.speedOverride = Math.max(0.0, Math.min(500.0, s));
                }
                case "tough", "stance", "toughness" -> {
                    Double t = parseDoubleSafe(v);
                    if (t != null) cfg.toughnessOverride = Math.max(0.0, Math.min(5000.0, t));
                }
                case "weak", "weakness" -> cfg.weaknessMask = CombatSandboxConfig.parseWeaknessMask(v);
                case "res", "resist", "resistance" -> parseResistances(v, cfg);
                default -> {}
            }
        }

        if (requestedCount > 0) {
            int monsterId = baseMonsterForCount > 0 ? baseMonsterForCount
                    : (!cfg.waves.isEmpty() && !cfg.waves.get(0).isEmpty()
                            ? cfg.waves.get(0).get(0) : CombatSandboxConfig.DEFAULT_DUMMY_MONSTER_ID);
            List<Integer> wave1 = new ArrayList<>();
            for (int i = 0; i < requestedCount; i++) wave1.add(monsterId);
            cfg.waves = new ArrayList<>(List.of(wave1));
        }

        if (shouldArena) {
            String arenaErr = mgr.teleportToArena(shouldSpawn);
            mgr.syncTabletNow(false);
            if (arenaErr != null) {
                args.sendMessage("設定を更新しました:\n" + cfg.describe() + "\n" + arenaErr);
            } else {
                args.sendMessage("検証アリーナへ移動しました！"
                        + (shouldSpawn ? "到着後に目の前へカスタム検証エネミーを自動召喚します。" : "`/sim spawn` で目の前に召喚できます。")
                        + "\n" + cfg.describe());
            }
            return;
        }

        mgr.syncTabletNow(false);
        if (shouldSpawn) {
            String err = mgr.spawnSandboxDummy(true);
            if (err != null) {
                args.sendMessage("設定を更新しました:\n" + cfg.describe() + "\n" + err);
            } else {
                args.sendMessage("カスタム検証エネミーを召喚しました！攻撃して戦闘を開始してください。\n" + cfg.describe()
                        + "\n※戦闘終了後に解析タブレットが自動表示されます（F12でいつでも開閉 / F11で敵実数値モニター切替）。");
            }
        } else {
            cfg.armed = true;
            args.sendMessage("検証バトル設定を更新しました（召喚なし）:\n" + cfg.describe()
                    + "\n`/sim spawn` で目の前に召喚できます。");
        }
    }

    private static List<List<Integer>> parseEnemyWaves(String raw) {
        List<List<Integer>> waves = new ArrayList<>();
        String[] waveParts = raw.split("[/|]");
        for (String wp : waveParts) {
            List<Integer> wave = new ArrayList<>();
            for (String item : wp.split(",")) {
                String s = item.trim().toLowerCase(Locale.ROOT);
                if (s.isEmpty()) continue;
                Integer preset = CombatSandboxConfig.PRESET_MONSTERS.get(s);
                if (preset != null) {
                    wave.add(preset);
                } else {
                    Integer id = parseIntSafe(s);
                    if (id != null && GameData.getMonsterExcelMap().containsKey(id)) {
                        wave.add(id);
                    }
                }
                if (wave.size() >= 5) break;
            }
            if (!wave.isEmpty()) waves.add(wave);
            if (waves.size() >= 3) break;
        }
        return waves;
    }

    private static void parseResistances(String raw, CombatSandboxConfig cfg) {
        String low = raw.trim().toLowerCase(Locale.ROOT);
        if (low.equals("reset") || low.equals("default")) {
            cfg.resOverrides.clear();
            return;
        }
        // Single numeric value sets all-element resistance (e.g. res=20 -> +20%, res=-20 -> -20%)
        Double single = parseDoubleSafe(low.replace("%", ""));
        if (single != null) {
            cfg.resOverrides.clear();
            double decimal = Math.abs(single) > 2.0 ? (single / 100.0) : single;
            cfg.resOverrides.put("all", Math.max(-1.0, Math.min(1.0, decimal)));
            return;
        }
        for (String part : low.split(",")) {
            int col = part.indexOf(':');
            if (col <= 0) continue;
            String el = CombatSandboxConfig.normalizeElementKey(part.substring(0, col));
            Double val = parseDoubleSafe(part.substring(col + 1).replace("%", ""));
            if (el != null && val != null) {
                double decimal = Math.abs(val) > 2.0 ? (val / 100.0) : val;
                cfg.resOverrides.put(el, Math.max(-1.0, Math.min(1.0, decimal)));
            }
        }
    }

    private static void copyInto(CombatSandboxConfig src, CombatSandboxConfig dst) {
        dst.presetName = src.presetName;
        dst.waves = new ArrayList<>();
        for (List<Integer> w : src.waves) dst.waves.add(new ArrayList<>(w));
        dst.level = src.level;
        dst.roundsLimit = src.roundsLimit;
        dst.infiniteHp = src.infiniteHp;
        dst.hpOverride = src.hpOverride;
        dst.hpMultiplier = src.hpMultiplier;
        dst.atkMultiplier = src.atkMultiplier;
        dst.defOverride = src.defOverride;
        dst.speedOverride = src.speedOverride;
        dst.toughnessOverride = src.toughnessOverride;
        dst.weaknessMask = src.weaknessMask;
        dst.resOverrides = new java.util.LinkedHashMap<>(src.resOverrides);
        dst.autoRespawn = src.autoRespawn;
        dst.armed = src.armed;
    }

    private void showInfo(CommandArgs args, CombatSandboxConfig cfg) {
        args.sendMessage("【カスタム検証バトル (/sim) 現在の設定】\n"
                + cfg.describe() + "\n"
                + "・状態: " + (cfg.armed ? "有効 (攻撃で検証戦開始)" : "待機") + " | 自動再召喚: " + (cfg.autoRespawn ? "ON" : "OFF") + "\n"
                + "・召喚: /sim spawn ｜ 検証アリーナへ移動: /sim arena ｜ 詳しい使い方: /sim help");
    }

    private void showHelp(CommandArgs args) {
        args.sendMessage("【/sim カスタム検証バトル 使い方】\n"
                + "・enemy=<プリセット|ID> : dummy/elite/boss/kafka/cocolia/svarog/hoolay/argenti/flame/zandar 等（`,`で配置、`/`で複数ウェーブ）\n"
                + "・count=<1-5> : 敵の数（1〜5体）\n"
                + "・lv=<1-95> : 敵レベル\n"
                + "・hp=<inf|実数|倍率> : 無限体力 hp=inf（不死身サンドバッグ） / hp=5m / hpx=3.0\n"
                + "・rounds=<0-99> : ラウンド上限（0で無制限）\n"
                + "・res=<値 or 属性:値> : 全耐性 res=20 / 属性別 res=fire:40,ice:-20 / res=reset\n"
                + "・weak=<属性|all|none> : 弱点上書き例 weak=ice,quantum / weak=all\n"
                + "・spd=<値> / tough=<値> / def=<値> / atk=<倍率(0で無抵抗カカシ)>\n"
                + "例: /sim enemy=kafka count=3 lv=90 hp=5m rounds=5 res=20 weak=all atk=0");
    }

    private static Integer parseIntSafe(String s) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return null; }
    }

    private static Double parseDoubleSafe(String s) {
        try { return Double.parseDouble(s.trim()); } catch (Exception e) { return null; }
    }

    private static Double parseNumberWithSuffix(String s) {
        if (s == null || s.isBlank()) return null;
        String clean = s.trim().toLowerCase(Locale.ROOT).replace(",", "");
        double mult = 1.0;
        if (clean.endsWith("m")) { mult = 1_000_000.0; clean = clean.substring(0, clean.length() - 1); }
        else if (clean.endsWith("k")) { mult = 1_000.0; clean = clean.substring(0, clean.length() - 1); }
        else if (clean.endsWith("万")) { mult = 10_000.0; clean = clean.substring(0, clean.length() - 1); }
        Double base = parseDoubleSafe(clean);
        return base != null ? base * mult : null;
    }
}
