package emu.lunarcore.command.commands;

import java.util.Locale;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaToolkit;

@Command(
        label = "freecam",
        aliases = {"fc", "cam"},
        permission = "player.freecam",
        requireTarget = true,
        desc = "/freecam [on | off | speed <1〜80>] - 自由視点カメラ切替（F8キーでも切替。WASD移動・E/Q上下・右ドラッグ/IJKL回転・Z/Xズーム）"
)
public class FreecamCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }
        String sub = args.get(0).trim().toLowerCase(Locale.ROOT);
        if (sub.equals("speed")) {
            String rawSpd = args.get(1).trim();
            try {
                double spd = ClientLuaToolkit.clampFreecamSpeed(Double.parseDouble(rawSpd));
                ClientLuaToolkit.sendFreecam(target.getSession(), "speed", spd);
                args.sendMessage(String.format(Locale.ROOT, "フリーカメラ移動速度を【%.1f】に設定しました。", spd));
            } catch (NumberFormatException e) {
                args.sendMessage("使い方: /freecam speed <1〜80> （例: /freecam speed 15）");
            }
            return;
        }

        String mode = sub.isEmpty() ? "toggle" : sub;
        ClientLuaToolkit.sendFreecam(target.getSession(), mode, null);
        switch (mode) {
            case "on", "true", "1" ->
                    args.sendMessage("フリーカメラを【ON】にしました。（WASD移動・E/Q上下・右ドラッグ/IJKL回転・Shift加速・Z/Xズーム・【F8】で解除）");
            case "off", "false", "0", "reset" ->
                    args.sendMessage("フリーカメラを【OFF】にし、通常カメラへ戻しました。");
            default ->
                    args.sendMessage("フリーカメラを切り替えました。（【F8】キーでもいつでも切替・解除できます）");
        }
    }
}
