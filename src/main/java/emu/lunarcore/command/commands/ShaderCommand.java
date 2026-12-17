package emu.lunarcore.command.commands;

import java.util.Locale;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaStudio;

@Command(
        label = "shader",
        aliases = {"mat", "material", "look", "style"},
        permission = "player.panel",
        requireTarget = true,
        desc = "/shader [hologram | ghost | glow | pink | gold | metal | reset] - 操作キャラの質感・マテリアル見た目を変更します"
)
public class ShaderCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }
        String preset = args.get(0).trim().toLowerCase(Locale.ROOT);
        if (preset.isEmpty()) {
            args.sendMessage("使い方: /shader [hologram | ghost | glow | pink | gold | metal | reset]");
            return;
        }
        ClientLuaStudio.sendShader(target.getSession(), preset);
        if (preset.equals("reset") || preset.equals("off") || preset.equals("normal") || preset.equals("default")) {
            args.sendMessage("キャラの質感・シェーダーを元に戻しました。");
        } else {
            args.sendMessage("キャラの質感を【" + preset + "】に変更しました！（戻すには /shader reset）");
        }
    }
}
