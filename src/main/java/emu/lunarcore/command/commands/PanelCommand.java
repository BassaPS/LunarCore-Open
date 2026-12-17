package emu.lunarcore.command.commands;

import java.util.Locale;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaToolkit;

@Command(
        label = "panel",
        aliases = {"menu", "toolkit", "lua"},
        permission = "player.panel",
        requireTarget = true,
        desc = "/panel [on | off | reset] - ゲーム内BASSAPSクイックパネル開閉（F9キーでも開閉・resetで全XLua設定を初期化）"
)
public class PanelCommand implements CommandHandler {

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
        ClientLuaToolkit.sendPanel(target.getSession(), mode);
        switch (mode) {
            case "on", "open", "show", "true", "1" ->
                    args.sendMessage("BASSAPS クイックパネルを開きました。（閉じるには【F9】キー）");
            case "off", "close", "hide", "false", "0" ->
                    args.sendMessage("BASSAPS クイックパネルを閉じました。");
            case "reset" ->
                    args.sendMessage("FPS・速度・カメラ・FOV・サイズ・ダッシュ・黒帯・HUD・UI非表示をすべて初期状態にリセットしました。");
            default ->
                    args.sendMessage("BASSAPS クイックパネルを切り替えました。（キーボードの【F9】キーでも開閉できます）");
        }
    }
}
