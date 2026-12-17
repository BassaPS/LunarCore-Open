package emu.lunarcore.command.commands;

import java.util.Locale;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaStudio;

@Command(
        label = "noclip",
        aliases = {"fly", "nc"},
        permission = "player.panel",
        requireTarget = true,
        desc = "/noclip [on | off | speed <1〜60>] - 空中浮遊＆壁すり抜け探索モード（F6キーでもON/OFF・WASD移動・Space上昇・Q下降・Shift加速）"
)
public class NoclipCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }
        String sub = args.get(0).trim().toLowerCase(Locale.ROOT);
        if (sub.equals("speed")) {
            try {
                double spd = ClientLuaStudio.clampNoclipSpeed(Double.parseDouble(args.get(1).trim()));
                ClientLuaStudio.sendNoclip(target.getSession(), "speed", spd);
                args.sendMessage(String.format(Locale.ROOT, "ノークリップ飛行速度を【%.1f】に設定しました。", spd));
            } catch (NumberFormatException e) {
                args.sendMessage("使い方: /noclip speed <1〜60>");
            }
            return;
        }
        String mode = sub.isEmpty() ? "toggle" : sub;
        ClientLuaStudio.sendNoclip(target.getSession(), mode, null);
        switch (mode) {
            case "on", "true", "1" ->
                    args.sendMessage("ノークリップ空中浮遊を【ON】にしました！（WASD移動・Space/E上昇・Q/Ctrl下降・Shift3倍速・【F6】で解除）");
            case "off", "false", "0", "reset" ->
                    args.sendMessage("ノークリップ空中浮遊を【OFF】にしました。");
            default ->
                    args.sendMessage("ノークリップ空中浮遊を切り替えました。（【F6】キーでも切替できます）");
        }
    }
}
