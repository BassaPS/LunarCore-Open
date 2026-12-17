package emu.lunarcore.command.commands;

import java.util.Locale;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaToolkit;

@Command(
        label = "scale",
        aliases = {"size", "giant", "mini"},
        permission = "player.scale",
        requireTarget = true,
        desc = "/scale [0.2〜5.0 | mini | giant | reset] - 探索中キャラの表示サイズを変更します（見た目のみ・DB影響なし）"
)
public class ScaleCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }
        String raw = args.get(0).trim().toLowerCase(Locale.ROOT);

        if (raw.isEmpty()) {
            args.sendMessage("使い方: /scale [0.2〜5.0 | mini | giant | reset] （例: /scale 0.5、/scale 2.5）");
            return;
        }

        if (raw.equals("reset") || raw.equals("normal") || raw.equals("default") || raw.equals("off")) {
            ClientLuaToolkit.sendScale(target.getSession(), null);
            args.sendMessage("キャラサイズを通常（1.0x）に戻しました。");
            return;
        }
        if (raw.equals("mini") || raw.equals("small") || raw.equals("chibi")) {
            ClientLuaToolkit.sendScale(target.getSession(), 0.5);
            args.sendMessage("キャラサイズを【0.5x（ミニチュア）】にしました。（戻すには /scale reset）");
            return;
        }
        if (raw.equals("giant") || raw.equals("big") || raw.equals("huge")) {
            ClientLuaToolkit.sendScale(target.getSession(), 2.5);
            args.sendMessage("キャラサイズを【2.5x（巨人）】にしました。（戻すには /scale reset）");
            return;
        }
        try {
            double val = ClientLuaToolkit.clampScale(Double.parseDouble(raw.replace("x", "")));
            if (Math.abs(val - 1.0) < 0.01) {
                ClientLuaToolkit.sendScale(target.getSession(), null);
                args.sendMessage("キャラサイズを通常（1.0x）に戻しました。");
            } else {
                ClientLuaToolkit.sendScale(target.getSession(), val);
                args.sendMessage(String.format(Locale.ROOT,
                        "キャラサイズを【%.2fx】に変更しました。（戻すには /scale reset）", val));
            }
        } catch (NumberFormatException e) {
            args.sendMessage("使い方: /scale [0.2〜5.0 | mini | giant | reset]");
        }
    }
}
