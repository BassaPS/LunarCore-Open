package emu.lunarcore.command.commands;

import java.util.Locale;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaToolkit;

@Command(
        label = "fps",
        aliases = {"framerate"},
        permission = "player.fps",
        requireTarget = true,
        desc = "/fps [60 | 120 | 144 | max | reset] - クライアントのFPS上限を変更・解放します（30〜360、maxで無制限）"
)
public class FpsCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }
        String raw = args.get(0).trim().toLowerCase(Locale.ROOT);
        if (args.getFlags() != null && args.getFlags().contains("-1")) {
            ClientLuaToolkit.sendFps(target.getSession(), -1);
            args.sendMessage("FPS上限を【無制限】に解放しました。（元に戻すには /fps reset）");
            return;
        }
        if (raw.isEmpty()) {
            ClientLuaToolkit.sendFps(target.getSession(), 120);
            args.sendMessage("FPS上限を【120】に設定しました。（元に戻すには /fps reset、無制限は /fps max）");
            return;
        }
        if (raw.equals("reset") || raw.equals("default") || raw.equals("off")) {
            ClientLuaToolkit.sendFps(target.getSession(), null);
            args.sendMessage("FPS上限をゲーム標準設定に戻しました。");
            return;
        }
        if (raw.equals("max") || raw.equals("unlimited") || raw.equals("unlock") || raw.equals("0") || raw.equals("-1")) {
            ClientLuaToolkit.sendFps(target.getSession(), -1);
            args.sendMessage("FPS上限を【無制限】に解放しました。（元に戻すには /fps reset）");
            return;
        }
        try {
            int val = Integer.parseInt(raw);
            int clamped = ClientLuaToolkit.clampFps(val);
            ClientLuaToolkit.sendFps(target.getSession(), clamped);
            if (clamped < 0) {
                args.sendMessage("FPS上限を【無制限】に解放しました。");
            } else {
                args.sendMessage("FPS上限を【" + clamped + " FPS】に設定しました。（元に戻すには /fps reset）");
            }
        } catch (NumberFormatException e) {
            args.sendMessage("使い方: /fps [30〜360 | max | reset] （例: /fps 120）");
        }
    }
}
