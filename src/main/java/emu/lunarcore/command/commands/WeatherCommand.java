package emu.lunarcore.command.commands;

import java.util.Locale;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaStudio;

@Command(
        label = "weather",
        aliases = {"particle", "fx", "vfx", "effect"},
        permission = "player.panel",
        requireTarget = true,
        desc = "/weather [snow | sakura | stars | rain | aura | trail | all | clear] - 雪・桜吹雪・星屑・雨・キャラオーラ・光の軌跡を演出"
)
public class WeatherCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }
        String mode = args.get(0).trim().toLowerCase(Locale.ROOT);
        if (mode.isEmpty()) {
            args.sendMessage("使い方: /weather [snow|sakura|stars|rain|aura|trail|all|clear]");
            return;
        }
        ClientLuaStudio.sendWeather(target.getSession(), mode);
        switch (mode) {
            case "clear", "off", "reset", "none" ->
                    args.sendMessage("天候・オーラ・光の軌跡パーティクルをすべて消去しました。");
            case "snow" -> args.sendMessage("天候演出【雪】を降らせました。（消すには /weather clear）");
            case "sakura", "petals" -> args.sendMessage("天候演出【桜吹雪】を降らせました。（消すには /weather clear）");
            case "stars", "sparkle" -> args.sendMessage("天候演出【星屑】を出現させました。（消すには /weather clear）");
            case "rain" -> args.sendMessage("天候演出【雨】を降らせました。（消すには /weather clear）");
            case "aura" -> args.sendMessage("キャラ周囲の【魔法オーラ】を切り替えました。");
            case "trail" -> args.sendMessage("キャラ移動時の【光の帯トレイル】を切り替えました。");
            case "all" -> args.sendMessage("【桜吹雪＋オーラ＋光の帯】をまとめてONにしました！");
            default -> args.sendMessage("パーティクル演出【" + mode + "】を適用しました。");
        }
    }
}
