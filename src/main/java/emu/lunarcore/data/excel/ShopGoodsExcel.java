package emu.lunarcore.data.excel;

import java.util.ArrayList;
import java.util.List;

import emu.lunarcore.data.GameData;
import emu.lunarcore.data.common.ItemParam;
import emu.lunarcore.data.resource.GameResource;
import emu.lunarcore.data.resource.ResourceType;
import emu.lunarcore.data.resource.ResourceType.LoadPriority;
import emu.lunarcore.proto.GoodsOuterClass.Goods;
import lombok.AccessLevel;
import lombok.Getter;

@Getter
@ResourceType(name = {"ShopGoodsConfig.json"}, loadPriority = LoadPriority.LOW)
public class ShopGoodsExcel extends GameResource {
    private int GoodsID;
    private int ItemID;
    private int ItemGroupID;
    private int ItemCount;
    private int ShopID;

    @Getter(AccessLevel.NONE)
    private int[] CurrencyList;
    @Getter(AccessLevel.NONE)
    private int[] CurrencyCostList;

    private transient List<ItemParam> costList;

    @Override
    public int getId() {
        return GoodsID;
    }

    public int getEffectiveItemID() {
        if (this.ItemID > 0) return this.ItemID;
        if (this.ItemGroupID > 0) return ShopItemGroupExcel.getDefaultItemId(this.ItemGroupID);
        return 0;
    }

    @Override
    public void onLoad() {
        // Skip if neither a direct item id nor a resolved rotating item group entry exists
        if (this.getEffectiveItemID() <= 0) return;

        // Add to shop excel
        ShopExcel shop = GameData.getShopExcelMap().get(this.ShopID);
        if (shop == null) return;

        shop.getGoods().put(this.GoodsID, this);

        // Cache currency cost
        if (CurrencyList != null && CurrencyCostList != null) {
            int len = Math.min(CurrencyList.length, CurrencyCostList.length);
            this.costList = new ArrayList<>(len);
            for (int i = 0; i < len; i++) {
                ItemParam param = new ItemParam(CurrencyList[i], CurrencyCostList[i]);
                this.costList.add(param);
            }
        } else {
            this.costList = new ArrayList<>();
        }

        // Done - Clear references to save memory
        this.CurrencyList = null;
        this.CurrencyCostList = null;
    }

    public Goods toProto() {
        var proto = Goods.newInstance()
                .setGoodsId(this.getGoodsID())
                .setItemId(this.getEffectiveItemID())
                .setEndTime(Integer.MAX_VALUE);

        return proto;
    }
}
