package emu.lunarcore.command.commands;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaService;

@Command(
        label = "hideui",
        aliases = {"ui", "hud"},
        permission = "player.hideui",
        requireTarget = true,
        desc = "/hideui [on | off | hud] - 画面UIの表示/非表示を切り替えます（ゲーム内F10キーでもいつでも切替・復帰可能）"
)
public class HideUiCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }

        String mode = args.get(0).trim().toLowerCase();
        if (mode.isEmpty()) {
            mode = "toggle";
        }
        ClientLuaService.sendHideUi(target.getSession(), mode);

        switch (mode) {
            case "on", "all", "hide", "true", "1" ->
                    args.sendMessage("画面UIを非表示にしました。キーボードの【F10】キーでいつでも元に戻せます。");
            case "hud", "page" ->
                    args.sendMessage("HUD（UIRoot/Page）を非表示にしました。（チャットは残ります・/hideui off または F10 で復帰）");
            case "off", "show", "false", "0", "reset" ->
                    args.sendMessage("画面UIを再表示しました。");
            default ->
                    args.sendMessage("画面UIの表示/非表示を切り替えました。（キーボードの【F10】キーでもいつでも切替・復帰できます）");
        }
    }
}
