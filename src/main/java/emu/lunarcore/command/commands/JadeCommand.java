package emu.lunarcore.command.commands;

import java.util.ArrayList;
import java.util.List;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.util.Utils;

@Command(
        label = "jade",
        aliases = {"hcoin", "ticket", "tickets"},
        permission = "player.give",
        requireTarget = true,
        desc = "/jade [星玉数] - 星玉（既定16,000）と星軌専用チケット×100・星軌チケット×100を付与します"
)
public class JadeCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        int jadeAmt = Utils.parseSafeInt(args.get(0));
        if (jadeAmt <= 0) jadeAmt = 16000;
        jadeAmt = Math.min(jadeAmt, 1_000_000);

        List<GameItem> items = new ArrayList<>();
        var jadeExcel = GameData.getItemExcelMap().get(1);
        if (jadeExcel != null) items.add(new GameItem(jadeExcel, jadeAmt));
        var passExcel = GameData.getItemExcelMap().get(101);
        if (passExcel != null) items.add(new GameItem(passExcel, 100));
        var specialExcel = GameData.getItemExcelMap().get(102);
        if (specialExcel != null) items.add(new GameItem(specialExcel, 100));

        target.getInventory().addItems(items, true);
        args.sendMessage("星玉 ×" + jadeAmt + "・星軌専用チケット ×100・星軌チケット ×100 を付与しました！");
    }
}
