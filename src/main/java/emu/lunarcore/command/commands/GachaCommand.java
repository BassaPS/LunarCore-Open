package emu.lunarcore.command.commands;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import emu.lunarcore.GameConstants;
import emu.lunarcore.LunarCore;
import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.AvatarExcel;
import emu.lunarcore.data.excel.EquipmentExcel;
import emu.lunarcore.data.excel.ItemExcel;
import emu.lunarcore.game.gacha.GachaBanner;
import emu.lunarcore.game.gacha.GachaService;
import emu.lunarcore.game.gacha.PlayerGachaInfo;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.packet.GachaAssetAvailability4752;
import emu.lunarcore.server.packet.NativeGachaCatalog4752;
import emu.lunarcore.server.packet.send.PacketGetGachaInfoScRsp;
import emu.lunarcore.util.JsonUtils;

@Command(
        label = "gacha",
        aliases = {"warp", "pickup", "banner"},
        permission = "player.gacha",
        requireTarget = true,
        desc = "/gacha [info | pickup <ID|名前> | rate <1-100> | clear | limited <on|off> | preset <一覧|4.8|4.7|4.7b|4.6|fate|4.5|3.7|classic> | reset] - ガチャ設定・カスタムPU・限定バナー切替"
)
public class GachaCommand implements CommandHandler {
    private static volatile Map<String, String> jpTextMapCache;

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }
        GachaService gacha = target.getServer().getGachaService();
        String sub = args.size() > 0 ? args.get(0).toLowerCase(Locale.ROOT) : "info";

        switch (sub) {
            case "info", "status", "list" -> showInfo(args, target, gacha);
            case "pickup", "pu", "set", "target" -> handlePickup(args, target, gacha);
            case "rate", "chance" -> handleRate(args, target);
            case "clear", "off", "unset" -> handleClear(args, target);
            case "limited", "event", "banners" -> handleLimited(args, target);
            case "preset", "lineup", "pool" -> handlePreset(args, target, gacha);
            case "reset" -> handleReset(args, target);
            default -> {
                // Allow shorthand `/gacha 1514` or `/gacha エレン` directly as pickup
                if (tryResolveAndApplyPickup(args, target, gacha, args.get(0))) {
                    return;
                }
                showUsage(args);
            }
        }
    }

    private void showInfo(CommandArgs args, Player player, GachaService gacha) {
        PlayerGachaInfo info = player.getGachaInfo();
        boolean limitedOn = GachaAssetAvailability4752.isLimitedBannersEnabled();
        String presetKey = gacha.getActivePresetKey();
        GachaService.BannerPreset preset = GachaService.getLimitedPresets().get(presetKey);

        List<Integer> activeIds = new ArrayList<>();
        for (int id : new int[] {4001, 2001, 2002, 3001, 3002, 1001}) {
            if (gacha.getGachaBanners().containsKey(id) && isCatalogAvailableSafe(id)) {
                activeIds.add(id);
            }
        }

        StringBuilder sb = new StringBuilder();
        sb.append("【ガチャ設定 (安全モード: 4001/1001)】\n");
        sb.append("・限定キャラPU枠 (4001 初心者跳躍・回数無制限): プリセット ")
                .append(presetKey).append(preset != null ? " [" + preset.label() + "]" : "").append("\n");
        sb.append("・カスタムPUキャラ: ")
                .append(info.getCustomPickupAvatarId() > 0 ? formatItem(info.getCustomPickupAvatarId()) : "なし (4001は上記プリセット適用)").append("\n");
        sb.append("・カスタムPU光円錐: ")
                .append(info.getCustomPickupWeaponId() > 0 ? formatItem(info.getCustomPickupWeaponId()) : "なし").append("\n");
        sb.append("・PU排出率: ").append(info.getEffectiveCustomPickupRate()).append("% (すり抜け後は次回確定)\n");
        sb.append("・恒常天井: ").append(info.getCeilingNum()).append("/").append(GameConstants.GACHA_CEILING_MAX)
                .append(info.isCeilingClaimed() ? " (交換済)" : "").append("\n");
        sb.append("※4001で限定プリセット/推しキャラ、1001で全★5＋推しキャラ＆光円錐を引けます！\n");
        sb.append("  例: /gacha preset 4.7b ｜ /gacha pickup エレン ｜ /gacha rate 100");
        args.sendMessage(sb.toString());
    }

    private void handlePickup(CommandArgs args, Player player, GachaService gacha) {
        if (args.size() < 2) {
            args.sendMessage("使い方: /gacha pickup <キャラID / 光円錐ID / 日本語名> (例: /gacha pickup 1514 または /gacha pickup エレン)");
            return;
        }
        String query = joinFrom(args, 1);
        if (!tryResolveAndApplyPickup(args, player, gacha, query)) {
            args.sendMessage("★5キャラ・★5光円錐が見つかりませんでした: " + query
                    + "\nヒント: ID指定 (例: 1515=アストラ, 1514=エレン, 1513=アベンチュリン, 1512=ロビン, 23067等) や一部名称で検索できます。");
        }
    }

    private boolean tryResolveAndApplyPickup(CommandArgs args, Player player, GachaService gacha, String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) return false;
        String query = rawQuery.trim();
        Integer numericId = tryParseInt(query);

        if (numericId != null) {
            if (gacha.isValidFiveStarAvatar(numericId)) {
                player.getGachaInfo().setCustomPickupAvatarId(numericId);
                player.save();
                args.sendMessage("カスタムPUキャラを設定しました: " + formatItem(numericId)
                        + " (排出率 " + player.getGachaInfo().getEffectiveCustomPickupRate()
                        + "% / 恒常1001・限定キャラ跳躍に適用)");
                return true;
            }
            if (gacha.isValidFiveStarWeapon(numericId)) {
                player.getGachaInfo().setCustomPickupWeaponId(numericId);
                player.save();
                args.sendMessage("カスタムPU光円錐を設定しました: " + formatItem(numericId)
                        + " (排出率 " + player.getGachaInfo().getEffectiveCustomPickupRate()
                        + "% / 恒常1001・限定光円錐跳躍に適用)");
                return true;
            }
            return false;
        }

        String needle = query.toLowerCase(Locale.ROOT);
        Map<String, String> jp = getJpTextMap();
        List<Integer> matchedAvatars = new ArrayList<>();
        for (AvatarExcel av : GameData.getAvatarExcelMap().values()) {
            int id = av.getAvatarID();
            if (!gacha.isValidFiveStarAvatar(id)) continue;
            String jpName = lookupText(jp, av.getAvatarName());
            String nameKey = av.getNameKey() != null ? av.getNameKey() : "";
            if (matches(needle, jpName, nameKey)) {
                matchedAvatars.add(id);
            }
        }

        if (matchedAvatars.size() == 1) {
            int id = matchedAvatars.get(0);
            player.getGachaInfo().setCustomPickupAvatarId(id);
            player.save();
            args.sendMessage("カスタムPUキャラを設定しました: " + formatItem(id)
                    + " (排出率 " + player.getGachaInfo().getEffectiveCustomPickupRate() + "%)");
            return true;
        }
        if (matchedAvatars.size() > 1) {
            // Exact match preference
            for (int id : matchedAvatars) {
                AvatarExcel av = GameData.getAvatarExcelMap().get(id);
                String jpName = av != null ? lookupText(jp, av.getAvatarName()) : "";
                if (jpName.equalsIgnoreCase(query)) {
                    player.getGachaInfo().setCustomPickupAvatarId(id);
                    player.save();
                    args.sendMessage("カスタムPUキャラを設定しました: " + formatItem(id)
                            + " (排出率 " + player.getGachaInfo().getEffectiveCustomPickupRate() + "%)");
                    return true;
                }
            }
            StringBuilder sb = new StringBuilder("複数の★5キャラが一致しました。IDで指定してください:\n");
            int limit = Math.min(8, matchedAvatars.size());
            for (int i = 0; i < limit; i++) {
                sb.append("・").append(formatItem(matchedAvatars.get(i))).append("\n");
            }
            args.sendMessage(sb.toString().trim());
            return true;
        }

        List<Integer> matchedWeapons = new ArrayList<>();
        for (ItemExcel item : GameData.getItemExcelMap().values()) {
            int id = item.getId();
            if (!gacha.isValidFiveStarWeapon(id)) continue;
            String jpName = lookupText(jp, item.getItemName());
            if (matches(needle, jpName, "")) {
                matchedWeapons.add(id);
            }
        }
        if (matchedWeapons.size() == 1) {
            int id = matchedWeapons.get(0);
            player.getGachaInfo().setCustomPickupWeaponId(id);
            player.save();
            args.sendMessage("カスタムPU光円錐を設定しました: " + formatItem(id)
                    + " (排出率 " + player.getGachaInfo().getEffectiveCustomPickupRate() + "%)");
            return true;
        }
        if (matchedWeapons.size() > 1) {
            StringBuilder sb = new StringBuilder("複数の★5光円錐が一致しました。IDで指定してください:\n");
            int limit = Math.min(8, matchedWeapons.size());
            for (int i = 0; i < limit; i++) {
                sb.append("・").append(formatItem(matchedWeapons.get(i))).append("\n");
            }
            args.sendMessage(sb.toString().trim());
            return true;
        }

        return false;
    }

    private void handleRate(CommandArgs args, Player player) {
        if (args.size() < 2) {
            args.sendMessage("使い方: /gacha rate <1-100> (現在: " + player.getGachaInfo().getEffectiveCustomPickupRate() + "%)");
            return;
        }
        Integer rate = tryParseInt(args.get(1));
        if (rate == null || rate < 1 || rate > 100) {
            args.sendMessage("排出率は 1〜100 の整数で指定してください (例: /gacha rate 100)。");
            return;
        }
        player.getGachaInfo().setCustomPickupRate(rate);
        player.save();
        args.sendMessage("カスタムPU排出率を " + rate + "% に変更しました。");
    }

    private void handleClear(CommandArgs args, Player player) {
        player.getGachaInfo().clearCustomPickup();
        player.save();
        args.sendMessage("カスタムPU設定を解除しました（全★5ランダムに戻ります）。");
    }

    private void handleLimited(CommandArgs args, Player player) {
        GachaAssetAvailability4752.setLimitedBannersEnabled(false);
        player.sendPacket(new PacketGetGachaInfoScRsp(player.getSession()));
        args.sendMessage("4.7.54ベータクライアントには限定バナー用Prefab(2001/2002/3001/3002)が存在しないため、画面崩れ防止のため安全バナー(4001/1001)のみ表示しています。\n"
                + "代わりに【初心者跳躍(4001)】が回数無制限の限定キャラPUバナーとして動作します！\n"
                + "・ラインナップ切替: /gacha preset <4.7|4.7b|4.6|fate|4.5|3.7|classic>\n"
                + "・推しキャラ/光円錐指定: /gacha pickup <ID|名前> → /gacha rate 100");
    }

    private void handlePreset(CommandArgs args, Player player, GachaService gacha) {
        if (args.size() < 2 || args.get(1).equalsIgnoreCase("list")) {
            StringBuilder sb = new StringBuilder("【限定バナー プリセット一覧】(現在: ")
                    .append(gacha.getActivePresetKey()).append(")\n");
            for (GachaService.BannerPreset p : GachaService.getLimitedPresets().values()) {
                sb.append("・").append(p.key()).append(": ").append(p.label())
                        .append(" [2001=").append(Arrays.toString(p.char1Up5()))
                        .append(", 2002=").append(Arrays.toString(p.char2Up5()))
                        .append(", 3001=").append(Arrays.toString(p.weapon1Up5()))
                        .append(", 3002=").append(Arrays.toString(p.weapon2Up5())).append("]\n");
            }
            sb.append("切替: /gacha preset <キー>");
            args.sendMessage(sb.toString());
            return;
        }
        String key = args.get(1);
        if (!gacha.applyPreset(key)) {
            args.sendMessage("不明なプリセットです: " + key + " (/gacha preset list で確認)");
            return;
        }
        player.sendPacket(new PacketGetGachaInfoScRsp(player.getSession()));
        GachaService.BannerPreset preset = GachaService.getLimitedPresets().get(gacha.getActivePresetKey());
        args.sendMessage("限定バナープリセットを [" + preset.key() + "] " + preset.label() + " に切り替えました。"
                + (GachaAssetAvailability4752.isLimitedBannersEnabled()
                        ? " 跳躍画面を開き直すと反映されます。"
                        : " (限定バナーを表示するには /gacha limited on を実行してください)"));
    }

    private void handleReset(CommandArgs args, Player player) {
        player.getGachaInfo().resetNewbieAndPity();
        player.save();
        player.sendPacket(new PacketGetGachaInfoScRsp(player.getSession()));
        args.sendMessage("初心者跳躍(4001)の回数制限(0/50)と各バナーの天井・すり抜け保証をリセットしました。");
    }

    private void showUsage(CommandArgs args) {
        args.sendMessage("【/gacha コマンド一覧】\n"
                + "・/gacha info : 現在のガチャ設定・バナー一覧を表示\n"
                + "・/gacha pickup <ID|名前> : 推し★5キャラ/光円錐をカスタムPU設定 (恒常1001でも有効)\n"
                + "・/gacha rate <1-100> : カスタムPUの排出率を変更 (例: 100 で確定)\n"
                + "・/gacha clear : カスタムPUを解除\n"
                + "・/gacha limited <on|off> : 限定バナー(2001/2002/3001/3002)の表示切替\n"
                + "・/gacha preset <list|4.7|4.7b|4.6|fate|4.5|3.7|classic> : 限定PUラインナップ切替\n"
                + "・/gacha reset : 初心者跳躍(50連上限)とすり抜け保証をリセット\n"
                + "※チケット補充: /give 101 x100 (星軌チケット) / /give 102 x100 (星軌専用チケット)");
    }

    private static boolean isCatalogAvailableSafe(int id) {
        try {
            return NativeGachaCatalog4752.isAvailable(id);
        } catch (IllegalStateException ignored) {
            return GachaAssetAvailability4752.isAvailable(id);
        }
    }

    private static String formatItems(int[] ids) {
        if (ids == null || ids.length == 0) return "なし";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(formatItem(ids[i]));
        }
        return sb.toString();
    }

    private static String formatItem(int id) {
        Map<String, String> jp = getJpTextMap();
        AvatarExcel av = GameData.getAvatarExcelMap().get(id);
        if (av != null) {
            String name = lookupText(jp, av.getAvatarName());
            if (name.isEmpty() && av.getNameKey() != null) name = av.getNameKey();
            return name.isEmpty() ? String.valueOf(id) : name + " (" + id + ")";
        }
        ItemExcel item = GameData.getItemExcelMap().get(id);
        if (item != null) {
            String name = lookupText(jp, item.getItemName());
            return name.isEmpty() ? String.valueOf(id) : name + " (" + id + ")";
        }
        return String.valueOf(id);
    }

    private static boolean matches(String needle, String jpName, String nameKey) {
        if (jpName != null && !jpName.isEmpty() && jpName.toLowerCase(Locale.ROOT).contains(needle)) return true;
        return nameKey != null && !nameKey.isEmpty() && nameKey.toLowerCase(Locale.ROOT).contains(needle);
    }

    private static String lookupText(Map<String, String> map, long hash) {
        if (map == null || hash == 0) return "";
        String v = map.get(Long.toUnsignedString(hash));
        if (v != null) return v;
        v = map.get(Long.toString(hash));
        return v != null ? v : "";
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

    private static Integer tryParseInt(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static String joinFrom(CommandArgs args, int startIdx) {
        StringBuilder sb = new StringBuilder();
        for (int i = startIdx; i < args.size(); i++) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(args.get(i));
        }
        return sb.toString();
    }
}
