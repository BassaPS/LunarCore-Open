package emu.lunarcore.command.commands;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.util.Utils;

@Command(
        label = "bp",
        aliases = {"battlepass", "honor"},
        permission = "player.give",
        requireTarget = true,
        desc = "/bp [level <1-70> | unlock | max] - ナナシの勲功のレベル変更・プレミアム解放を行います"
)
public class BattlePassCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        var mgr = target.getPriorityAManager();
        var prog = mgr.getProgress();
        prog.normalize();

        String sub = args.get(0).trim().toLowerCase();
        if (sub.isEmpty()) {
            args.sendMessage("【ナナシの勲功】現在 Lv." + prog.getBpLevel()
                    + " / ティア: " + (prog.isBpPremiumUnlocked() ? "ナナシビトの褒章（解放済）" : "無料")
                    + "\n使い方: /bp level <1-70> | /bp unlock | /bp max"
                    + "\n※画面に勲功アイコンが出ていない場合は /time bp → 再ログイン で表示されます。");
            return;
        }

        switch (sub) {
            case "level", "lv" -> {
                int lv = Math.max(1, Math.min(70, Utils.parseSafeInt(args.get(1))));
                prog.setBpLevel(lv);
                target.save();
                syncBp(target);
                args.sendMessage("ナナシの勲功レベルを Lv." + lv + " に設定しました！");
            }
            case "unlock", "premium", "glory" -> {
                prog.setBpPremiumUnlocked(true);
                target.save();
                syncBp(target);
                args.sendMessage("ナナシビトの褒章（プレミアム報酬）を解放しました！");
            }
            case "max" -> {
                prog.setBpLevel(70);
                prog.setBpPremiumUnlocked(true);
                target.save();
                syncBp(target);
                args.sendMessage("ナナシの勲功を Lv.70＋プレミアム解放状態に設定しました！");
            }
            default -> args.sendMessage("使い方: /bp [level <1-70> | unlock | max]");
        }
    }

    private static void syncBp(Player target) {
        target.sendPacket(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_BATTLE_PASS_INFO_NOTIFY,
                NativePriorityA4752.battlePassInfoNotify(target)));
    }
}
