package emu.lunarcore.command.commands;

import java.util.Locale;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaStudio;

@Command(
        label = "pose",
        aliases = {"anim", "motion", "emote"},
        permission = "player.panel",
        requireTarget = true,
        desc = "/pose [freeze | list | play <番号|名前> | speed <倍率> | reset] - キャラのポーズ静止固定・任意モーション強制再生"
)
public class PoseCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }
        String sub = args.get(0).trim().toLowerCase(Locale.ROOT);
        if (sub.isEmpty()) {
            ClientLuaStudio.sendPose(target.getSession(), "toggle", null);
            args.sendMessage("キャラのポーズ静止固定を切り替えました。（モーション一覧は /pose list、解除は /pose reset）");
            return;
        }
        switch (sub) {
            case "freeze", "stop", "lock" -> {
                ClientLuaStudio.sendPose(target.getSession(), "freeze", null);
                args.sendMessage("現在のポーズでキャラを【静止固定】しました！（解除は /pose reset）");
            }
            case "unfreeze", "reset", "off", "normal" -> {
                ClientLuaStudio.sendPose(target.getSession(), "reset", null);
                args.sendMessage("キャラのポーズ固定・モーション再生を解除しました。");
            }
            case "list" -> {
                ClientLuaStudio.sendPose(target.getSession(), "list", null);
                args.sendMessage("操作中キャラのモーション一覧を画面左側に表示しました。（/pose play <番号または名前> で再生）");
            }
            case "play" -> {
                String clip = args.get(1).trim();
                if (clip.isEmpty()) {
                    args.sendMessage("使い方: /pose play <番号 または モーション名の一部> （一覧は /pose list）");
                    return;
                }
                ClientLuaStudio.sendPose(target.getSession(), "play", clip);
                args.sendMessage("モーション「" + clip + "」を再生しました！（好きな瞬間で /pose freeze で固定できます）");
            }
            case "speed" -> {
                String sp = args.get(1).trim();
                if (sp.isEmpty()) {
                    args.sendMessage("使い方: /pose speed <0.0〜4.0>");
                    return;
                }
                ClientLuaStudio.sendPose(target.getSession(), "speed", sp);
                args.sendMessage("キャラのアニメ再生速度を【" + sp + "x】に設定しました。");
            }
            default -> {
                // Allow shorthand `/pose <clipName>`
                ClientLuaStudio.sendPose(target.getSession(), "play", args.get(0).trim());
                args.sendMessage("モーション「" + args.get(0).trim() + "」の再生を試行しました。（一覧は /pose list）");
            }
        }
    }
}
