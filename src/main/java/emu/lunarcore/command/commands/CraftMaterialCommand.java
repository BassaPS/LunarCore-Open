package emu.lunarcore.command.commands;

import java.util.ArrayList;
import java.util.List;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.player.Player;

@Command(
        label = "craft",
        aliases = {"relicmat", "synth"},
        permission = "player.give",
        requireTarget = true,
        desc = "/craft - 遺物合成・再抽選に必要な素材セット（遺物残骸・自塑樹脂・遂願樹脂・信用ポイント）を一括付与します"
)
public class CraftMaterialCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        int[][] kit = {
                {235, 5000},     // 遺物残骸
                {236, 50},       // 自塑樹脂
                {237, 50},       // 遂願樹脂
                {238, 50},       // 変数サイコロ
                {2, 5_000_000}   // 信用ポイント
        };
        List<GameItem> granted = new ArrayList<>();
        for (int[] entry : kit) {
            var excel = GameData.getItemExcelMap().get(entry[0]);
            if (excel != null) {
                granted.add(new GameItem(excel, entry[1]));
            }
        }
        if (!granted.isEmpty()) {
            target.getInventory().addItems(granted, true);
        }
        args.sendMessage("遺物合成素材セットを付与しました！（遺物残骸×5000 / 自塑樹脂×50 / 遂願樹脂×50 / 変数サイコロ×50 / 信用ポイント×500万）");
    }
}
