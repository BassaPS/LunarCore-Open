package emu.lunarcore.command.commands;

import java.util.List;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.command.JpTextMapCatalog;

@Command(
        label = "id",
        aliases = {"search", "find", "lookup"},
        permission = "player.help",
        desc = "/id [キーワード] [item|avatar|lc|relic|theme|card|icon] - 日本語名またはIDからアイテム・キャラ等のIDを検索します"
)
public class IdSearchCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        String query = args.get(0).trim();
        if (query.isEmpty()) {
            args.sendMessage(
                    "【よく使うアイテムID一覧】\n"
                  + "・1 : 星玉 / 2 : 信用ポイント\n"
                  + "・101 : 星軌チケット / 102 : 星軌専用チケット\n"
                  + "・201 : 燃料（開拓力回復）\n"
                  + "・235 : 遺物残骸 / 236 : 自塑樹脂\n"
                  + "・237 : 遂願樹脂 / 238 : 変数サイコロ\n"
                  + "・253003 : 幻月・フーフー（プロフィールカード）\n"
                  + "・201217 : フォフォ（アイコン）\n"
                  + "検索例: /id 残骸、/id 黄泉 avatar、/id 壁紙 theme、/id 幻月"
            );
            return;
        }

        String category = args.get(1).trim();
        List<JpTextMapCatalog.Entry> hits = JpTextMapCatalog.search(query, category, 15);
        if (hits.isEmpty()) {
            args.sendMessage("「" + query + "」に一致するIDが見つかりませんでした。\n別のキーワードかカテゴリ指定（item / avatar / lc / relic / theme / card / icon）をお試しください。");
            return;
        }

        var sb = new StringBuilder("【検索結果: ").append(query).append("（上位").append(hits.size()).append("件）】\n");
        for (var e : hits) {
            sb.append("・").append(e.id()).append(" [").append(e.category()).append("] ").append(e.nameJp()).append("\n");
        }
        sb.append("付与例: /give ").append(hits.get(0).id()).append(" x100");
        args.sendMessage(sb.toString().trim());
    }
}
