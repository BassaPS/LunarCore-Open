package emu.lunarcore.command.commands;

import java.util.Locale;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaToolkit;

@Command(
        label = "perf",
        aliases = {"fpshud", "overlay", "statshud"},
        permission = "player.perf",
        requireTarget = true,
        desc = "/perf [on | off | toggle] - リアルタイムFPS・速度・FOV・座標HUDの表示を切り替えます"
)
public class PerfHudCommand implements CommandHandler {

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
        ClientLuaToolkit.sendPerfHud(target.getSession(), mode);
        switch (mode) {
            case "on", "show", "true", "1" ->
                    args.sendMessage("リアルタイム統計HUD（FPS・速度・座標）を【表示】にしました。");
            case "off", "hide", "false", "0", "reset" ->
                    args.sendMessage("リアルタイム統計HUDを【非表示】にしました。");
            default ->
                    args.sendMessage("リアルタイム統計HUDの表示を切り替えました。");
        }
    }
}
