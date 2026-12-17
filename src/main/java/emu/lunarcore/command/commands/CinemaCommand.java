package emu.lunarcore.command.commands;

import java.util.Locale;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaToolkit;

@Command(
        label = "cinema",
        aliases = {"letterbox", "moviebar"},
        permission = "player.cinema",
        requireTarget = true,
        desc = "/cinema [on | off | wide | slim] - 映画風21:9上下黒帯を表示/非表示にします（F10 UI非表示中も維持）"
)
public class CinemaCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }
        String mode = args.get(0).trim().toLowerCase(Locale.ROOT);
        if (mode.isEmpty()) {
            mode = "toggle";
        }
        Double ratio = switch (mode) {
            case "wide" -> 0.155;
            case "slim" -> 0.090;
            case "21:9", "on", "show", "true", "1" -> 0.125;
            default -> null;
        };
        ClientLuaToolkit.sendCinema(target.getSession(), mode, ratio);
        switch (mode) {
            case "on", "show", "true", "1", "21:9" ->
                    args.sendMessage("シネマティック黒帯（21:9）を【ON】にしました。（F10 UI非表示中もそのまま撮影できます）");
            case "wide" ->
                    args.sendMessage("シネマティック黒帯（極太シネマスコープ）を【ON】にしました。");
            case "slim" ->
                    args.sendMessage("シネマティック黒帯（スリム枠）を【ON】にしました。");
            case "off", "hide", "false", "0", "reset" ->
                    args.sendMessage("シネマティック黒帯を【OFF】にしました。");
            default ->
                    args.sendMessage("シネマティック黒帯を切り替えました。");
        }
    }
}
