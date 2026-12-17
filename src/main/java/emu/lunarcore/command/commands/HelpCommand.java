package emu.lunarcore.command.commands;

import java.util.*;

import emu.lunarcore.LunarCore;
import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;

@Command(
        label = "help",
        aliases = {"cmds", "command", "list", "?"},
        permission = "player.help",
        desc = "/help [all | コマンド名] - コマンド一覧・使い方を日本語表示します"
)
public class HelpCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        String sub = args.get(0).trim().toLowerCase();

        if (!sub.isEmpty() && !sub.equals("all")) {
            var handler = LunarCore.getCommandManager().getCommands().get(sub);
            if (handler == null) {
                args.sendMessage("コマンド「" + sub + "」は見つかりませんでした。/help で一覧を確認できます。");
                return;
            }
            Command cmd = handler.getData();
            String aliases = cmd.aliases().length > 0 ? " (別名: " + String.join(", ", cmd.aliases()) + ")" : "";
            args.sendMessage("【/" + cmd.label() + "】" + aliases + "\n" + cmd.desc());
            return;
        }

        if (sub.equals("all")) {
            var sb = new StringBuilder("【全コマンド一覧】\n");
            var labels = LunarCore.getCommandManager().getLabels().keySet().stream().sorted().toList();
            int count = 0;
            for (var label : labels) {
                Command cmd = LunarCore.getCommandManager().getLabels().get(label).getClass().getAnnotation(Command.class);
                if (cmd == null || !LunarCore.getCommandManager().checkPermission(args.getSender(), cmd)) continue;
                sb.append("・/").append(cmd.label());
                if (cmd.aliases().length > 0) sb.append(" (").append(String.join("/", cmd.aliases())).append(")");
                sb.append("\n");
                count++;
                if (count % 15 == 0) {
                    args.sendMessage(sb.toString().trim());
                    sb.setLength(0);
                }
            }
            if (sb.length() > 0) args.sendMessage(sb.toString().trim());
            args.sendMessage("詳細を見たい場合は /help <コマンド名> を送信してください。");
            return;
        }

        // Default concise Japanese quick-reference guide (uses 【】/・/『』 which survive HSR chat filter and get RichText-styled by ClientLua)
        args.sendMessage(
                "【BASSAPS コマンド早見表】 "
              + "【ID検索・付与】 "
              + "・/id [キーワード] : アイテム・キャラ・光円錐等のIDを日本語検索 "
              + "・/give [ID] x[数] [lv数 r凸 p昇格] : アイテム/キャラ付与 "
              + "・/craft : 遺物合成素材セット一括付与 (残骸/自塑/遂願/信用P) "
              + "・/jade [数] : 星玉＆星軌チケット一括付与 "
              + "・/gacha [pickup|rate|limited|preset|reset] : カスタムPU・限定ガチャ切替 "
              + "・/memoir [info|sync|unlock|tp] : 常時略伝4種確認・解放・ワープ "
              + "・/sim [gui|inf|arena|enemy|count|lv|hp|res|weak|spd|tough|rounds] : カスタム検証戦＆無限HPカカシ "
              + "・/gui (/cmd /pad /dps) : コマンドGUI・戦闘後タブレット解析(F12)・敵実数値(F11)・5編成保存比較 "
              + "・/cosmetic [card ID] : スマホ壁紙・アイコン・カード・スキン全解放 "
              + "・/giveall [materials|avatars|lightcones|relics|unlocks|skins|food]"
        );
        args.sendMessage(
                "【育成・開拓力・システム】 "
              + "・/maxavatar [team|all|ID] : キャラLv80・昇格6・6凸・軌跡MAX "
              + "・/avatar ／ /buildavatar : キャラ・遺物の詳細調整 "
              + "・/stamina [値|full|on|off] : 開拓力変更＆消費ON/OFF切替 "
              + "・/bp [level 1-70|unlock|max] : ナナシの勲功調整 "
              + "・/heal ／ /energy ／ /refill : HP・EP・秘技P回復 "
              + "・/password [新パスワード] : アカウント＆SRTools共通パスワード設定 "
              + "・/wm [文字(||で改行)|size|off|reset] : 左下BASSAPS表示を変更 "
              + "・/hideui [on|off|hud|full] : 画面UI非表示/復帰（『F10キー』でも切替可） "
              + "・/gender [男|女] ／ /daily ／ /mission ／ /rogueskip ／ /unstuck"
        );
        args.sendMessage(
                "【XLua 拡張・撮影・快適ツール】 "
              + "・/panel [on|off|reset] : クイック操作パネル開閉（『F9キー』・resetで全解除） "
              + "・/fps [60|120|144|max|reset] : FPS上限解放 "
              + "・/speed [0|0.25〜5|pause|reset] : 倍速・スロー・一時停止（『F7キー』） "
              + "・/freecam [on|off|speed] : 自由視点カメラ（『F8キー』・WASD/EQ/右ドラッグ） "
              + "・/fov [15〜120|reset] ／ /dither [off|on] : 視野角変更・接近透明化OFF "
              + "・/cinema [on|off|wide|slim] ／ /perf [on|off] : 映画21:9黒帯・統計HUD "
              + "・/sign [spawn|here|screen|hide] : 初期地点の3Dホログラム案内ボード表示 "
              + "・/mood [sunset|night|cyber|mono|light] ／ /weather [snow|sakura|stars|aura|trail] "
              + "・/gallery [spawn|here|list|clear] : 複数ポスター3Dギャラリー展開 "
              + "・/pose [freeze|list|play] ／ /clone [spawn|circle|clear] ／ /shader [hologram|gold|ghost] "
              + "・/noclip [on|off|speed] : 空中浮遊・壁すり抜け（『F6キー』） "
              + "・/scale [0.2〜5|mini|giant|reset] ／ /movespeed [1〜3|reset] : サイズ・爆速ダッシュ "
              + "・/announce [秒数] メッセージ : 全員へ画面上部テロップ配信（管理者） "
              + "【ヒント】 全コマンドは『/help all』、詳細は『/help コマンド名』"
        );
    }

}
