package emu.lunarcore.command.commands;

import java.util.Locale;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaToolkit;

@Command(
        label = "dither",
        aliases = {"nodither", "closeup"},
        permission = "player.dither",
        requireTarget = true,
        desc = "/dither [off | on | toggle] - カメラ接近時のキャラ透明化を無効化/復元します（超アップ撮影向け）"
)
public class DitherCommand implements CommandHandler {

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
        ClientLuaToolkit.sendDither(target.getSession(), mode);
        switch (mode) {
            case "off", "disable", "nodither", "closeup", "true", "1" ->
                    args.sendMessage("キャラ接近時の透明化を【無効化】しました。（超アップ撮影できます・戻すには /dither on）");
            case "on", "enable", "normal", "false", "0", "reset" ->
                    args.sendMessage("キャラ接近時の透明化を【通常】に戻しました。");
            default ->
                    args.sendMessage("キャラ接近時の透明化設定を切り替えました。");
        }
    }
}
