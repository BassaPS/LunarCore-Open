package emu.lunarcore.game.shop;

import java.util.ArrayList;
import java.util.List;

import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.ItemExcel;
import emu.lunarcore.data.excel.ShopExcel;
import emu.lunarcore.data.excel.ShopGoodsExcel;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.BaseGameService;
import emu.lunarcore.server.game.GameServer;

public class ShopService extends BaseGameService {

    public ShopService(GameServer server) {
        super(server);
    }

    public List<GameItem> buyGoods(Player player, int shopId, int goodsId, int count) {
        return buyGoods(player, shopId, goodsId, count, 0);
    }

    public List<GameItem> buyGoods(Player player, int shopId, int goodsId, int count, int requestedItemId) {
        if (player == null || count <= 0) return null;

        // Get shop and goods excels
        ShopExcel shop = GameData.getShopExcelMap().get(shopId);
        if (shop == null) return null;
        
        ShopGoodsExcel goods = shop.getGoods().get(goodsId);
        if (goods == null) return null;
        
        int resolvedItemId = goods.getItemID() > 0 ? goods.getItemID()
                : (requestedItemId > 0 ? requestedItemId : goods.getEffectiveItemID());
        ItemExcel itemExcel = GameData.getItemExcelMap().get(resolvedItemId);
        if (itemExcel == null) return null;
        
        var costList = goods.getCostList();
        // Verify item params
        if (costList != null && !costList.isEmpty() && !player.getInventory().hasItems(costList, count)) {
            return null;
        }
        
        // Handle payment
        if (costList != null && !costList.isEmpty()) {
            player.getInventory().removeItemsByParams(costList, count);
            for (var cost : costList) {
                player.getMiscSystemsManager().recordCityShopSpend(shopId, cost.getId(), cost.getCount() * count);
            }
        }
        
        // Buy items
        List<GameItem> items = new ArrayList<>();
        int perPurchase = Math.max(1, goods.getItemCount());

        if (!itemExcel.isEquippable()) {
            GameItem item = new GameItem(itemExcel, perPurchase * count);
            items.add(item);
        } else {
            int num = perPurchase * count;
            for (int i = 0; i < num; i++) {
                GameItem item = new GameItem(itemExcel, 1);
                items.add(item);
            }
        }
        
        // Add to inventory (showHint=false since BuyGoodsScRsp.return_item_list renders the purchase reward popup)
        player.getInventory().addItems(items, false);
        
        return items;
    }
}
