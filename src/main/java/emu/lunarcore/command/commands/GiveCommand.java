package emu.lunarcore.command.commands;

import java.util.LinkedList;
import java.util.List;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.command.JpTextMapCatalog;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.ItemExcel;
import emu.lunarcore.game.avatar.GameAvatar;
import emu.lunarcore.game.enums.ItemMainType;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.util.Utils;

@Command(
        label = "give", 
        aliases = {"g", "item"}, 
        permission = "player.give", 
        requireTarget = true, 
        desc = "/give <ID> [x<数量>] [lv<レベル>] [r<凸/重畳>] [p<昇格>] - アイテム・キャラ・光円錐・遺物を付与します（ID検索は /id）"
)
public class GiveCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        if (args.getList().isEmpty()) {
            args.sendMessage("使い方: /give <ID> [x<数>] [lv<数> r<数> p<数>]\n例: /give 235 x1000（遺物残骸） / ID検索は /id <名前>");
            return;
        }
        // Setup items
        List<GameItem> items = new LinkedList<>();
        
        // Get amount to give
        int amount = Math.max(args.getAmount(), 1);
        
        // Parse items
        for (String arg : args.getList()) {
            // Parse item id
            int itemId = Utils.parseSafeInt(arg);
            
            ItemExcel itemData = GameData.getItemExcelMap().get(itemId);
            if (itemData == null) {
                args.sendMessage("アイテムID「" + arg + "」は存在しません。/id " + arg + " で検索してみてください。");
                continue;
            }
            
            String jpName = JpTextMapCatalog.getItemName(itemId);
            int actualCount = amount;
            // Add item
            if (itemData.getItemMainType() == ItemMainType.AvatarCard) {
                // Add avatar to target
                GameAvatar avatar = new GameAvatar(itemData.getId());
                args.setProperties(avatar);
                args.getTarget().addAvatar(avatar);
                actualCount = 1;
            } else if (itemData.isEquippable()) {
                // Make sure we dont go over the inventory limit
                var tab = args.getTarget().getInventory().getTabByItemType(itemData.getItemMainType());
                actualCount = Math.min(amount, tab.getAvailableCapacity());
                
                // Add items
                for (int i = 0; i < actualCount; i++) {
                    GameItem item = new GameItem(itemData);
                    args.setProperties(item);
                    
                    items.add(item);
                }
            } else {
                items.add(new GameItem(itemData, amount));
            }
            
            // Send Japanese confirmation message
            args.sendMessage("付与しました: " + jpName + " (ID:" + itemId + ") ×" + actualCount);
        }
        
        // Add to player inventory
        if (!items.isEmpty()) {
            args.getTarget().getInventory().addItems(items, true);
        }
    }
}
