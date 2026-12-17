package emu.lunarcore.command.commands;

import java.util.Locale;

import emu.lunarcore.GameConstants;
import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaToolkit;
import emu.lunarcore.util.Position;

@Command(
        label = "sign",
        aliases = {"guide", "board", "signboard"},
        permission = "player.panel",
        requireTarget = true,
        desc = "/sign [spawn | here | screen | hide | reload] - 初期ログイン地点の3Dホログラム案内ボードを表示・移動・拡大表示します"
)
public class SignCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }

        String sub = args.get(0).trim().toLowerCase(Locale.ROOT);
        double scale = ClientLuaToolkit.DEFAULT_SIGN_SCALE;
        String arg1 = args.get(1).trim();
        if (!arg1.isEmpty()) {
            try {
                scale = Math.max(0.3, Math.min(3.0, Double.parseDouble(arg1.replace("x", ""))));
            } catch (NumberFormatException ignored) {
            }
        }

        switch (sub) {
            case "", "spawn", "tp", "home" -> {
                if (!ClientLuaToolkit.isInitialSpawnScene(target.getPlaneId(), target.getFloorId())) {
                    target.loadScene(
                            GameConstants.START_PLANE_ID,
                            GameConstants.START_FLOOR_ID,
                            GameConstants.START_ENTRY_ID,
                            GameConstants.START_POS.clone(),
                            new Position(),
                            true
                    );
                    args.sendMessage("初期ログイン地点（宇宙ステーション「ヘルタ」）へ移動しました。3Dホログラム案内ボードが目の前に表示されます！");
                } else {
                    ClientLuaToolkit.sendGuideBoardAt(
                            target.getSession(),
                            ClientLuaToolkit.INITIAL_SIGN_X,
                            ClientLuaToolkit.INITIAL_SIGN_Y,
                            ClientLuaToolkit.INITIAL_SIGN_Z,
                            scale,
                            false
                    );
                    args.sendMessage("初期ログイン地点に 3Dホログラム案内ボードを表示しました。（/sign here で目の前へ移動、/sign screen で画面拡大も可）");
                }
            }
            case "here", "front", "move" -> {
                ClientLuaToolkit.sendGuideBoardInFront(target.getSession(), scale, false);
                args.sendMessage("3Dホログラム案内ボードを現在の目の前へ配置しました！（消すには /sign hide）");
            }
            case "screen", "2d", "popup", "open" -> {
                ClientLuaToolkit.sendGuideBoardScreen(target.getSession(), "toggle", false);
                args.sendMessage("案内ボードの2D拡大表示を切り替えました。");
            }
            case "hide", "off", "clear" -> {
                ClientLuaToolkit.sendGuideBoardHide(target.getSession());
                ClientLuaToolkit.sendGuideBoardScreen(target.getSession(), "off", false);
                args.sendMessage("3Dホログラム案内ボードを非表示にしました。");
            }
            case "reload" -> {
                ClientLuaToolkit.sendGuideBoardInFront(target.getSession(), scale, true);
                args.sendMessage("案内ボード画像（data/guide-board.jpg）を再読み込みして目の前に表示しました。");
            }
            default -> args.sendMessage("使い方: /sign [spawn | here | screen | hide | reload]");
        }
    }
}
