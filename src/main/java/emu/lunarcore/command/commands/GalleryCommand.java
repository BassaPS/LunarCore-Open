package emu.lunarcore.command.commands;

import java.util.Locale;
import java.util.Map;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaStudio;

@Command(
        label = "gallery",
        aliases = {"poster", "posters", "hologram"},
        permission = "player.panel",
        requireTarget = true,
        desc = "/gallery [spawn | here <名前> [倍率] | list | clear | remove <名前>] - 複数の3Dホログラム看板・ポスターを並べてギャラリー化します"
)
public class GalleryCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }
        String sub = args.get(0).trim().toLowerCase(Locale.ROOT);
        if (sub.isEmpty() || sub.equals("spawn") || sub.equals("arch")) {
            double scale = 0.95;
            String a1 = args.get(1).trim();
            if (!a1.isEmpty()) {
                try { scale = Double.parseDouble(a1.replace("x", "")); } catch (NumberFormatException ignored) { }
            }
            ClientLuaStudio.sendGalleryArch(target.getSession(), scale, false);
            args.sendMessage("目の前に【3面ホログラムギャラリー】（案内・スタートガイド・スタジオ操作）を展開しました！（消すには /gallery clear）");
            return;
        }
        if (sub.equals("list")) {
            Map<String, String> posters = ClientLuaStudio.listAvailablePosters();
            var sb = new StringBuilder("【利用可能なポスター一覧】 ");
            for (var e : posters.entrySet()) {
                sb.append("・").append(e.getKey()).append(" (").append(e.getValue()).append(") ");
            }
            sb.append("※ data/gallery/<名前>.jpg を追加して /gallery here <名前> で配置できます");
            args.sendMessage(sb.toString());
            return;
        }
        if (sub.equals("clear") || sub.equals("off") || sub.equals("reset")) {
            ClientLuaStudio.sendGalleryClear(target.getSession(), null);
            args.sendMessage("配置済みのギャラリーポスターをすべて撤去しました。");
            return;
        }
        if (sub.equals("remove") || sub.equals("del")) {
            String key = args.get(1).trim();
            if (key.isEmpty()) {
                args.sendMessage("使い方: /gallery remove <ポスター名>");
                return;
            }
            ClientLuaStudio.sendGalleryClear(target.getSession(), key);
            args.sendMessage("ポスター「" + key + "」を撤去しました。");
            return;
        }
        if (sub.equals("here") || sub.equals("add") || sub.equals("place")) {
            String key = args.get(1).trim();
            if (key.isEmpty()) key = "studio";
            double scale = 1.0;
            String a2 = args.get(2).trim();
            if (!a2.isEmpty()) {
                try { scale = Double.parseDouble(a2.replace("x", "")); } catch (NumberFormatException ignored) { }
            }
            boolean ok = ClientLuaStudio.sendGalleryPlaceHere(target.getSession(), key, scale, true);
            if (!ok) {
                args.sendMessage("ポスター「" + key + "」が見つかりませんでした。/gallery list で一覧を確認できます。");
            } else {
                args.sendMessage("ポスター「" + key + "」を目の前に配置しました！（最大8枚まで並べられます）");
            }
            return;
        }
        args.sendMessage("使い方: /gallery [spawn | here <guide|studio|info|画像名> | list | clear | remove <名前>]");
    }
}
