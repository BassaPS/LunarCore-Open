package emu.lunarcore.command.commands;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.combat.CombatAnalyticsData;
import emu.lunarcore.game.combat.CombatAnalyticsData.CombatReport;
import emu.lunarcore.game.combat.CombatAnalyticsData.RoundDamageRecord;
import emu.lunarcore.game.combat.CombatAnalyticsManager;
import emu.lunarcore.game.player.Player;

@Command(
        label = "dps",
        aliases = {"pad", "tablet", "gui", "cmd", "report", "meter", "parse", "combat"},
        permission = "player.dps",
        requireTarget = true,
        desc = "/dps (/gui /pad) [ui | close | popup <on|off> | monitor <on|off> | save <1-5> | list | compare <A> <B>] - 戦闘解析タブレット・コマンドGUI・5編成比較"
)
public class DpsCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }
        CombatAnalyticsManager mgr = target.getCombatAnalyticsManager();
        if (args.size() == 0) {
            String raw = args.getRaw() != null ? args.getRaw().trim().toLowerCase(Locale.ROOT) : "";
            int tab = (raw.startsWith("/gui") || raw.startsWith("!gui") || raw.startsWith("gui")
                    || raw.startsWith("/cmd") || raw.startsWith("!cmd") || raw.startsWith("cmd")) ? 5 : 0;
            mgr.openTablet(tab);
            args.sendMessage("BASSAPS タブレット＆コマンドGUIを開きました（F12 または ESC で閉じる）。");
            return;
        }

        String sub = args.get(0).toLowerCase(Locale.ROOT);
        switch (sub) {
            case "ui", "pad", "tablet", "open" -> {
                mgr.openTablet(0);
                args.sendMessage("BASSAPS タブレットを開きました（F12 / ESC で閉じる）。");
            }
            case "gui", "cmd" -> {
                mgr.openTablet(5);
                args.sendMessage("コマンドGUIタブを開きました（F12 / ESC で閉じる）。");
            }
            case "close", "hide" -> {
                mgr.closeTablet();
                args.sendMessage("戦闘解析タブレットを閉じました。");
            }
            case "popup", "autoopen" -> handlePopup(args, mgr);
            case "monitor", "enemy", "hud", "overlay" -> handleMonitor(args, mgr);
            case "auto", "summary" -> handleAutoSummary(args, target, mgr);
            case "log", "last", "detail", "report" -> {
                CombatReport last = mgr.getData().lastReport;
                args.sendMessage(last == null
                        ? "直近の戦闘レポートはまだありません。戦闘終了後に自動集計されます。"
                        : CombatAnalyticsManager.formatDetailedReport("直近の戦闘詳細", last));
            }
            case "save" -> handleSave(args, mgr);
            case "list", "slots" -> handleList(args, mgr);
            case "show", "view", "get" -> handleShow(args, mgr);
            case "compare", "cmp", "diff" -> handleCompare(args, mgr);
            case "del", "delete", "remove" -> handleDelete(args, mgr);
            case "_sync" -> handleSilentRoundSync(args, mgr);
            case "_live" -> handleSilentLiveReport(args, mgr);
            case "help", "info", "?" -> showHelp(args, mgr);
            default -> {
                if (sub.equals("on") || sub.equals("off")) {
                    mgr.setHudEnabled(sub.equals("on"));
                    args.sendMessage("戦闘中の敵実数値モニターを " + (sub.equals("on") ? "ON" : "OFF") + " にしました（F11でも切替可）。");
                    return;
                }
                showHelp(args, mgr);
            }
        }
    }

    private void handlePopup(CommandArgs args, CombatAnalyticsManager mgr) {
        boolean next = args.size() < 2
                ? !mgr.isTabletAutoOpen()
                : (args.get(1).equalsIgnoreCase("on") || args.get(1).equalsIgnoreCase("true") || args.get(1).equals("1"));
        mgr.setTabletAutoOpen(next);
        args.sendMessage("戦闘終了後の解析タブレット自動表示を " + (next ? "ON" : "OFF") + " にしました。");
    }

    private void handleMonitor(CommandArgs args, CombatAnalyticsManager mgr) {
        if (args.size() < 2) {
            boolean next = !mgr.isHudEnabled();
            mgr.setHudEnabled(next);
            args.sendMessage("戦闘中の敵実数値モニターを " + (next ? "ON" : "OFF") + " にしました（F11でも切替可）。");
            return;
        }
        String mode = args.get(1).toLowerCase(Locale.ROOT);
        boolean on = mode.equals("on") || mode.equals("true") || mode.equals("1");
        mgr.setHudEnabled(on);
        args.sendMessage("戦闘中の敵実数値モニターを " + (on ? "ON" : "OFF") + " にしました（F11でも切替可）。");
    }

    private void handleAutoSummary(CommandArgs args, Player player, CombatAnalyticsManager mgr) {
        boolean next = args.size() < 2
                ? !mgr.getData().autoChatSummary
                : (args.get(1).equalsIgnoreCase("on") || args.get(1).equalsIgnoreCase("true") || args.get(1).equals("1"));
        mgr.getData().autoChatSummary = next;
        player.save();
        args.sendMessage("戦闘終了時のチャット要約通知を " + (next ? "ON" : "OFF") + " にしました。");
    }

    private void handleSave(CommandArgs args, CombatAnalyticsManager mgr) {
        if (args.size() < 2) {
            args.sendMessage("使い方: /dps save <1-5> [編成ラベル]  (例: /dps save 1 エレン軸 5R検証)");
            return;
        }
        Integer slot = parseSlot(args.get(1));
        if (slot == null) {
            args.sendMessage("スロット番号は 1〜" + CombatAnalyticsData.MAX_SLOTS + " で指定してください。");
            return;
        }
        StringBuilder label = new StringBuilder();
        for (int i = 2; i < args.size(); i++) {
            if (label.length() > 0) label.append(' ');
            label.append(args.get(i));
        }
        if (!mgr.saveSlot(slot, label.toString())) {
            args.sendMessage("保存できる直近の戦闘データがありません。先に戦闘を行ってから `/dps save " + slot + "` を実行してください。");
            return;
        }
        CombatReport saved = mgr.getSlot(slot);
        args.sendMessage(String.format(Locale.US,
                "スロット #%d に保存し、タブレットにも反映しました（サーバーDB永続保存）:\n・%s | 総ダメ %,.0f | %dR | R平均 %,.0f/R | DPAV %,.0f",
                slot, saved.label, saved.totalDamage, saved.roundsElapsed, saved.dmgPerRound, saved.dpav));
    }

    private void handleList(CommandArgs args, CombatAnalyticsManager mgr) {
        Map<Integer, CombatReport> slots = mgr.getAllSlots();
        StringBuilder sb = new StringBuilder("【保存済み編成データ（最大" + CombatAnalyticsData.MAX_SLOTS + "枠 / サーバーDB保存）】\n");
        for (int i = 1; i <= CombatAnalyticsData.MAX_SLOTS; i++) {
            CombatReport r = slots.get(i);
            if (r == null) {
                sb.append("  #").append(i).append(": （空き）\n");
            } else {
                sb.append(String.format(Locale.US,
                        "  #%d: %s | 総ダメ %,.0f | %dR (%,.0f/R) | DPAV %,.0f\n",
                        i, r.label, r.totalDamage, r.roundsElapsed, r.dmgPerRound, r.dpav));
            }
        }
        sb.append("※タブレットで閲覧・比較: F12 または /dps ｜ 詳細: /dps show <1-5> ｜ 削除: /dps del <1-5>");
        args.sendMessage(sb.toString());
    }

    private void handleShow(CommandArgs args, CombatAnalyticsManager mgr) {
        if (args.size() < 2) {
            args.sendMessage("使い方: /dps show <1-5>");
            return;
        }
        Integer slot = parseSlot(args.get(1));
        if (slot == null) {
            args.sendMessage("スロット番号は 1〜" + CombatAnalyticsData.MAX_SLOTS + " で指定してください。");
            return;
        }
        CombatReport r = mgr.getSlot(slot);
        if (r == null) {
            args.sendMessage("スロット #" + slot + " は空です。`/dps list` で確認してください。");
            return;
        }
        args.sendMessage(CombatAnalyticsManager.formatDetailedReport("保存スロット #" + slot, r));
    }

    private void handleCompare(CommandArgs args, CombatAnalyticsManager mgr) {
        if (args.size() < 3) {
            args.sendMessage("使い方: /dps compare <スロットA> <スロットB>  (例: /dps compare 1 2)");
            return;
        }
        Integer a = parseSlot(args.get(1));
        Integer b = parseSlot(args.get(2));
        if (a == null || b == null) {
            args.sendMessage("スロット番号は 1〜" + CombatAnalyticsData.MAX_SLOTS + " で指定してください。");
            return;
        }
        args.sendMessage(CombatAnalyticsManager.formatComparison(a, mgr.getSlot(a), b, mgr.getSlot(b)));
    }

    private void handleDelete(CommandArgs args, CombatAnalyticsManager mgr) {
        if (args.size() < 2) {
            args.sendMessage("使い方: /dps del <1-5>");
            return;
        }
        Integer slot = parseSlot(args.get(1));
        if (slot == null) {
            args.sendMessage("スロット番号は 1〜" + CombatAnalyticsData.MAX_SLOTS + " で指定してください。");
            return;
        }
        if (mgr.deleteSlot(slot)) {
            args.sendMessage("スロット #" + slot + " の保存データを削除しました。");
        } else {
            args.sendMessage("スロット #" + slot + " は既に空です。");
        }
    }

    private void handleSilentRoundSync(CommandArgs args, CombatAnalyticsManager mgr) {
        if (args.size() < 2) return;
        String payload = args.get(1);
        List<RoundDamageRecord> rounds = new ArrayList<>();
        for (String entry : payload.split(",")) {
            String[] p = entry.split(":");
            if (p.length < 2) continue;
            try {
                int rIdx = Integer.parseInt(p[0].trim());
                double dmg = Double.parseDouble(p[1].trim());
                double av = p.length >= 3 ? Double.parseDouble(p[2].trim()) : 0.0;
                if (rIdx > 0 && dmg >= 0) {
                    rounds.add(new RoundDamageRecord(rIdx, dmg, av));
                }
            } catch (NumberFormatException ignored) {}
        }
        if (!rounds.isEmpty()) {
            mgr.recordLiveRoundTelemetry(rounds);
        }
    }

    /** Silent live battle report upload: `/dps _live <rounds>|<av>|<r1:d1,...>|<avId:dmg:sk1=v1;sk2=v2,...>` */
    private void handleSilentLiveReport(CommandArgs args, CombatAnalyticsManager mgr) {
        String raw = args.getRaw();
        if (raw == null) return;
        int idx = raw.toLowerCase(Locale.ROOT).indexOf("_live");
        if (idx < 0) return;
        String payload = raw.substring(idx + 5).trim();
        if (payload.isEmpty()) return;
        String[] parts = payload.split("\\|", -1);
        int roundsElapsed = 1;
        double totalAv = 0.0;
        try { if (parts.length > 0 && !parts[0].isBlank()) roundsElapsed = Math.max(1, Integer.parseInt(parts[0].trim())); } catch (Exception ignored) {}
        try { if (parts.length > 1 && !parts[1].isBlank()) totalAv = Math.max(0.0, Double.parseDouble(parts[1].trim())); } catch (Exception ignored) {}

        List<RoundDamageRecord> rounds = new ArrayList<>();
        if (parts.length > 2 && !parts[2].isBlank()) {
            for (String entry : parts[2].split(",")) {
                String[] rp = entry.split(":");
                if (rp.length < 2) continue;
                try {
                    int rIdx = Integer.parseInt(rp[0].trim());
                    double dmg = Double.parseDouble(rp[1].trim());
                    double av = rp.length >= 3 ? Double.parseDouble(rp[2].trim()) : 0.0;
                    if (rIdx > 0 && dmg >= 0) rounds.add(new RoundDamageRecord(rIdx, dmg, av));
                } catch (Exception ignored) {}
            }
        }

        List<CombatAnalyticsData.AvatarDamageRecord> avatars = new ArrayList<>();
        if (parts.length > 3 && !parts[3].isBlank()) {
            for (String entry : parts[3].split(",")) {
                String[] ap = entry.split(":", 3);
                if (ap.length < 2) continue;
                try {
                    int avId = Integer.parseInt(ap[0].trim());
                    double dmg = Double.parseDouble(ap[1].trim());
                    if (dmg <= 0 && avId <= 0) continue;
                    var rec = new CombatAnalyticsData.AvatarDamageRecord();
                    rec.avatarId = avId;
                    rec.name = avId > 0 ? CombatAnalyticsManager.resolveAvatarName(avId) : "Team";
                    rec.level = 80;
                    rec.totalDamage = dmg;
                    if (ap.length >= 3 && !ap[2].isBlank()) {
                        for (String sk : ap[2].split(";")) {
                            int eq = sk.indexOf('=');
                            if (eq <= 0) continue;
                            String skName = sk.substring(0, eq).trim();
                            double skDmg = Double.parseDouble(sk.substring(eq + 1).trim());
                            if (!skName.isEmpty() && skDmg > 0) {
                                rec.damageBySkillType.merge(skName, skDmg, Double::sum);
                            }
                        }
                    }
                    avatars.add(rec);
                } catch (Exception ignored) {}
            }
        }
        mgr.recordLiveBattleTelemetry(roundsElapsed, totalAv, rounds, avatars);
    }

    private void showHelp(CommandArgs args, CombatAnalyticsManager mgr) {
        args.sendMessage("【戦闘解析タブレット＆5編成比較 (/dps / /pad)】\n"
                + "・/dps (または F12) : 戦闘解析タブレットを開く（ESC/×で閉じる）\n"
                + "・戦闘後タブレット自動表示: " + (mgr.isTabletAutoOpen() ? "ON" : "OFF") + " (切替: /dps popup on|off)\n"
                + "・戦闘中の敵実数値モニター: " + (mgr.isHudEnabled() ? "ON" : "OFF") + " (切替: F11 または /dps monitor on|off)\n"
                + "・/dps save <1-5> [編成名] : 直近の戦闘データをサーバーへ永続保存（最大5編成）\n"
                + "・/dps log ／ /dps list ／ /dps show <1-5> ／ /dps compare <A> <B> ／ /dps del <1-5>\n"
                + "・カスタム敵検証バトル: /sim help （検証アリーナ移動: /sim arena）");
    }

    private static Integer parseSlot(String raw) {
        try {
            int n = Integer.parseInt(raw.trim());
            return (n >= 1 && n <= CombatAnalyticsData.MAX_SLOTS) ? n : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
