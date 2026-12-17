package emu.lunarcore.data.excel;

import emu.lunarcore.data.resource.GameResource;
import emu.lunarcore.data.resource.ResourceType;
import emu.lunarcore.data.resource.ResourceType.LoadPriority;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import lombok.Getter;

@Getter
@ResourceType(name = {"ShopItemGroupConfig.json"}, loadPriority = LoadPriority.NORMAL)
public class ShopItemGroupExcel extends GameResource {
    private static final Int2IntMap GROUP_ITEM_MAP = new Int2IntOpenHashMap();
    private static final Int2IntMap GROUP_ORDER_MAP = new Int2IntOpenHashMap();

    private int GroupID;
    private int RotateOrder;
    private int ItemID;

    @Override
    public int getId() {
        return (GroupID << 8) | (RotateOrder & 0xFF);
    }

    @Override
    public void onLoad() {
        if (this.GroupID <= 0 || this.ItemID <= 0) return;
        int currentOrder = GROUP_ORDER_MAP.getOrDefault(this.GroupID, Integer.MAX_VALUE);
        if (this.RotateOrder < currentOrder) {
            GROUP_ORDER_MAP.put(this.GroupID, this.RotateOrder);
            GROUP_ITEM_MAP.put(this.GroupID, this.ItemID);
        }
    }

    public static int getDefaultItemId(int groupId) {
        return GROUP_ITEM_MAP.getOrDefault(groupId, 0);
    }
}
