package emu.lunarcore.command.commands;

import java.util.Locale;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaStudio;

@Command(
        label = "clone",
        aliases = {"mannequin", "decoy", "statue"},
        permission = "player.panel",
        requireTarget = true,
        desc = "/clone [spawn | freeze | circle <2〜6> | clear] - 操作キャラの分身マネキンを配置（キャラ切替で複数キャラ記念撮影OK）"
)
public class CloneCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }
        String sub = args.get(0).trim().toLowerCase(Locale.ROOT);
        if (sub.isEmpty() || sub.equals("spawn") || sub.equals("add")) {
            ClientLuaStudio.sendClone(target.getSession(), "spawn", 1);
            args.sendMessage("推しキャラの分身マネキンを目の前に配置しました！（キャラ切替して何度でも追加・全削除は /clone clear）");
            return;
        }
        if (sub.equals("freeze") || sub.equals("statue")) {
            ClientLuaStudio.sendClone(target.getSession(), "freeze", 1);
            args.sendMessage("現在のポーズで静止したマネキンを配置しました！（全削除は /clone clear）");
            return;
        }
        if (sub.equals("circle") || sub.equals("ring")) {
            int count = 4;
            String a1 = args.get(1).trim();
            if (!a1.isEmpty()) {
                try { count = Math.max(2, Math.min(6, Integer.parseInt(a1))); } catch (NumberFormatException ignored) { }
            }
            ClientLuaStudio.sendClone(target.getSession(), "circle", count);
            args.sendMessage("自分の周囲に " + count + " 体のマネキンを円形配置しました！（全削除は /clone clear）");
            return;
        }
        if (sub.equals("clear") || sub.equals("off") || sub.equals("reset")) {
            ClientLuaStudio.sendClone(target.getSession(), "clear", 1);
            args.sendMessage("配置した分身マネキンをすべて削除しました。");
            return;
        }
        args.sendMessage("使い方: /clone [spawn | freeze | circle <2〜6> | clear]");
    }
}
