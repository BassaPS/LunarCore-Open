package emu.lunarcore.command.commands;

import java.util.Locale;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaToolkit;

@Command(
        label = "speed",
        aliases = {"timescale", "slowmo", "pause", "freeze"},
        permission = "player.speed",
        requireTarget = true,
        desc = "/speed [0 | 0.1〜5.0 | pause | reset] - ゲーム速度変更（倍速・スロー・完全一時停止。F7キーで一時停止切替）"
)
public class SpeedCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }
        String raw = args.get(0).trim().toLowerCase(Locale.ROOT);

        if (raw.isEmpty()) {
            args.sendMessage("使い方: /speed [0 | 0.25 | 0.5 | 1 | 2 | 3 | 4 | pause | reset] （F7キーで一時停止切替）");
            return;
        }

        if (raw.equals("reset") || raw.equals("normal") || raw.equals("off") || raw.equals("default")) {
            ClientLuaToolkit.sendSpeed(target.getSession(), null);
            args.sendMessage("ゲーム速度を通常（ゲーム標準制御）に戻しました。");
            return;
        }
        if (raw.equals("pause") || raw.equals("freeze") || raw.equals("stop")) {
            ClientLuaToolkit.sendSpeed(target.getSession(), 0.0);
            args.sendMessage("時間を【完全一時停止】しました。（解除は【F7】キーまたは /speed reset）");
            return;
        }
        try {
            double val = Double.parseDouble(raw.replace("x", ""));
            double clamped = ClientLuaToolkit.clampSpeed(val);
            if (Math.abs(clamped - 1.0) < 0.001) {
                ClientLuaToolkit.sendSpeed(target.getSession(), null);
                args.sendMessage("ゲーム速度を【1.0x（標準）】に戻しました。");
            } else if (clamped <= 0.001) {
                ClientLuaToolkit.sendSpeed(target.getSession(), 0.0);
                args.sendMessage("時間を【完全一時停止】しました。（解除は【F7】キーまたは /speed reset）");
            } else {
                ClientLuaToolkit.sendSpeed(target.getSession(), clamped);
                args.sendMessage(String.format(Locale.ROOT,
                        "ゲーム速度を【%.2fx】に変更しました。（元に戻すには /speed reset、一時停止は【F7】）", clamped));
            }
        } catch (NumberFormatException e) {
            args.sendMessage("使い方: /speed [0〜5.0 | pause | reset] （例: /speed 3、/speed 0.25）");
        }
    }
}
