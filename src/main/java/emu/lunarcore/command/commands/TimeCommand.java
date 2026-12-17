package emu.lunarcore.command.commands;

import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;

import emu.lunarcore.LunarCore;
import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;

@Command(
        label = "time",
        aliases = {"clock", "date", "spooftime"},
        permission = "server.time",
        requireTarget = false,
        desc = "/time [bp | real | YYYY-MM-DD] - サーバー時刻を確認・切替します（bp でナナシの勲功開催期間 2025-02-01 へ変更、再ログインで反映）"
)
public class TimeCommand implements CommandHandler {
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.systemDefault());

    @Override
    public void execute(CommandArgs args) {
        String sub = args.get(0).trim().toLowerCase();
        var cfg = LunarCore.getConfig().getServerTime();

        if (sub.isEmpty()) {
            String cur = FMT.format(Instant.ofEpochMilli(LunarCore.currentServerTime()));
            args.sendMessage("現在のサーバー時刻: " + cur + "（擬似時刻: " + (cfg.isSpoofTime() ? "ON" : "OFF") + "）\n"
                    + "使い方: /time bp（ナナシの勲功表示用 2025-02-01） | /time real（現在時刻に戻す） | /time YYYY-MM-DD");
            return;
        }

        if (sub.equals("real") || sub.equals("reset") || sub.equals("off")) {
            cfg.spoofTime = false;
            LunarCore.updateServerTimeOffset();
            args.sendMessage("サーバー時刻を実時刻（" + FMT.format(Instant.ofEpochMilli(LunarCore.currentServerTime()))
                    + "）に戻しました。※クライアントへ反映するには再ログインしてください。");
            return;
        }

        String dateStr = sub.equals("bp") ? "2025-02-01" : sub;
        try {
            Date parsed = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(dateStr + " 12:00:00");
            cfg.spoofDate = parsed;
            cfg.spoofTime = true;
            LunarCore.updateServerTimeOffset();
            args.sendMessage("サーバー時刻を " + dateStr + " 12:00:00 に設定しました！"
                    + (sub.equals("bp") ? "\nナナシの勲功（シーズン16）を表示するには一度再ログインしてください。" : "\n※再ログインでクライアントに反映されます。"));
        } catch (Exception e) {
            args.sendMessage("日付の形式が正しくありません。例: /time bp | /time real | /time 2025-02-01");
        }
    }
}
