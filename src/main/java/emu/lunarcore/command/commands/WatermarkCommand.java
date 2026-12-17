package emu.lunarcore.command.commands;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaService;

@Command(
        label = "watermark",
        aliases = {"wm"},
        permission = "player.watermark",
        requireTarget = true,
        desc = "/watermark [テキスト (||で改行) | size <数値> | off | reset] - 左下のBASSAPSウォーターマーク表示を変更・初期化します"
)
public class WatermarkCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }

        String raw = args.getRaw() == null ? "" : args.getRaw().trim();
        if (raw.isEmpty()) {
            ClientLuaService.sendWatermark(target.getSession(), null, null);
            args.sendMessage("【BASSAPS】 左下のグラデーションウォーターマークを再適用しました。");
            return;
        }

        String lower = raw.toLowerCase();
        if (lower.equals("reset") || lower.equals("default")) {
            ClientLuaService.sendWatermarkReset(target.getSession());
            args.sendMessage("【BASSAPS】 左下の表示をクライアント標準へ戻しました。");
            return;
        }
        if (lower.equals("off") || lower.equals("hide")) {
            ClientLuaService.sendWatermarkHide(target.getSession());
            args.sendMessage("【BASSAPS】 左下のウォーターマークを非表示にしました。（『/wm』で再表示）");
            return;
        }
        if (lower.startsWith("size ")) {
            String numStr = raw.substring(5).trim();
            try {
                int size = Integer.parseInt(numStr);
                ClientLuaService.sendWatermark(target.getSession(), null, size);
                args.sendMessage("【BASSAPS】 ウォーターマークのフォントサイズを『" + size + "』に変更しました。");
            } catch (NumberFormatException e) {
                args.sendMessage("【使い方】 『/wm size 数値』（例: /wm size 64）");
            }
            return;
        }

        ClientLuaService.sendWatermark(target.getSession(), raw, null);
        args.sendMessage("【BASSAPS】 左下のウォーターマークを更新しました（改行は『||』）: " + raw);
    }
}
