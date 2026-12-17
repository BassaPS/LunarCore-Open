package emu.lunarcore.command.commands;

import java.util.Locale;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaToolkit;

@Command(
        label = "movespeed",
        aliases = {"dash", "runspeed"},
        permission = "player.movespeed",
        requireTarget = true,
        desc = "/movespeed [1.0〜3.0 | reset] - 探索ダッシュ爆速モードの倍率を設定します"
)
public class MoveSpeedCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }
        String raw = args.get(0).trim().toLowerCase(Locale.ROOT);
        if (raw.isEmpty()) {
            ClientLuaToolkit.sendMoveSpeed(target.getSession(), 1.8);
            args.sendMessage("探索ダッシュ爆速モードを【1.8x】にしました。（戻すには /movespeed reset）");
            return;
        }
        if (raw.equals("reset") || raw.equals("off") || raw.equals("normal") || raw.equals("default")) {
            ClientLuaToolkit.sendMoveSpeed(target.getSession(), null);
            args.sendMessage("探索移動速度を通常（1.0x）に戻しました。");
            return;
        }
        try {
            double val = ClientLuaToolkit.clampMoveSpeed(Double.parseDouble(raw.replace("x", "")));
            if (val <= 1.01) {
                ClientLuaToolkit.sendMoveSpeed(target.getSession(), null);
                args.sendMessage("探索移動速度を通常（1.0x）に戻しました。");
            } else {
                ClientLuaToolkit.sendMoveSpeed(target.getSession(), val);
                args.sendMessage(String.format(Locale.ROOT,
                        "探索ダッシュ爆速モードを【%.2fx】に設定しました。（戻すには /movespeed reset）", val));
            }
        } catch (NumberFormatException e) {
            args.sendMessage("使い方: /movespeed [1.0〜3.0 | reset] （例: /movespeed 2.0）");
        }
    }
}
