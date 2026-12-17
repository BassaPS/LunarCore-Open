package emu.lunarcore.command.commands;

import java.util.Locale;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaStudio;

@Command(
        label = "mood",
        aliases = {"atmosphere", "sky", "fog", "light", "studio"},
        permission = "player.panel",
        requireTarget = true,
        desc = "/mood [sunset | night | cyber | mono | sakura | bright | reset] ／ /mood light [on|off|warm|cool|pink|gold <強さ>] - 世界の照明・霧・撮影スポットライトを変更"
)
public class MoodCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }
        String sub = args.get(0).trim().toLowerCase(Locale.ROOT);
        if (sub.isEmpty()) {
            args.sendMessage("使い方: /mood [sunset|night|cyber|mono|sakura|bright|reset] ／ /mood light [on|off|warm|cool|pink|gold]");
            return;
        }
        if (sub.equals("light") || sub.equals("spot") || sub.equals("spotlight")) {
            String mode = args.get(1).trim().toLowerCase(Locale.ROOT);
            String color = "white";
            Double inten = null;
            if (mode.isEmpty()) {
                mode = "toggle";
            } else if (mode.equals("warm") || mode.equals("cool") || mode.equals("cyan") || mode.equals("pink") || mode.equals("gold") || mode.equals("white")) {
                color = mode;
                mode = "on";
            }
            String arg2 = args.get(2).trim().toLowerCase(Locale.ROOT);
            if (!arg2.isEmpty()) {
                if (arg2.equals("warm") || arg2.equals("cool") || arg2.equals("cyan") || arg2.equals("pink") || arg2.equals("gold") || arg2.equals("white")) {
                    color = arg2;
                } else {
                    try { inten = Double.parseDouble(arg2); } catch (NumberFormatException ignored) { }
                }
            }
            String arg3 = args.get(3).trim();
            if (!arg3.isEmpty() && inten == null) {
                try { inten = Double.parseDouble(arg3); } catch (NumberFormatException ignored) { }
            }
            ClientLuaStudio.sendSpotlight(target.getSession(), mode, color, inten);
            if (mode.equals("off") || mode.equals("reset")) {
                args.sendMessage("撮影用スポットライトを【OFF】にしました。");
            } else {
                args.sendMessage("キャラ正面の撮影用スポットライトを切り替えました（色: " + color + "）。");
            }
            return;
        }

        ClientLuaStudio.sendMood(target.getSession(), sub);
        if (sub.equals("reset") || sub.equals("off") || sub.equals("normal") || sub.equals("default")) {
            args.sendMessage("ワールドのライティング・空・霧を通常状態へ戻しました。");
        } else {
            args.sendMessage("ワールドの雰囲気を【" + sub + "】へ変更しました。（戻すには /mood reset、顔照らしは /mood light on）");
        }
    }
}
