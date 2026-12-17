package emu.lunarcore.command.commands;

import java.util.Locale;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaToolkit;

@Command(
        label = "fov",
        permission = "player.fov",
        requireTarget = true,
        desc = "/fov [15〜120 | reset] - カメラ視野角（FOV）を変更します（小さいほど望遠アップ、大きいほど広角）"
)
public class FovCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }
        String raw = args.get(0).trim().toLowerCase(Locale.ROOT);
        if (raw.isEmpty() || raw.equals("reset") || raw.equals("default") || raw.equals("off")) {
            ClientLuaToolkit.sendFov(target.getSession(), null);
            args.sendMessage("カメラ視野角（FOV）を標準に戻しました。");
            return;
        }
        try {
            double fov = ClientLuaToolkit.clampFov(Double.parseDouble(raw));
            ClientLuaToolkit.sendFov(target.getSession(), fov);
            args.sendMessage(String.format(Locale.ROOT, "カメラ視野角（FOV）を【%.0f】に設定しました。（戻すには /fov reset）", fov));
        } catch (NumberFormatException e) {
            args.sendMessage("使い方: /fov [15〜120 | reset] （例: /fov 40、/fov 90）");
        }
    }
}
