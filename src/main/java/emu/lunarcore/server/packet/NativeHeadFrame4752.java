package emu.lunarcore.server.packet;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import emu.lunarcore.data.excel.ItemExcel;
import emu.lunarcore.data.resource.ExcelMap;
import emu.lunarcore.game.enums.ItemMainType;
import emu.lunarcore.game.enums.ItemSubType;
import emu.lunarcore.proto.HeadIconFrameInfoOuterClass.HeadIconFrameInfo;
import emu.lunarcore.proto.MaterialOuterClass.Material;
import it.unimi.dsi.fastutil.ints.IntArrays;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;

/**
 * Read-only 4.7.52 inventory view of legacy, permanently owned head frames.
 *
 * Storage keeps the existing ownership set. Only outbound messages receive the
 * pinned M7H expiry value; no items, ownership or database fields are created.
 * The timestamp is a finite reference policy, not a recovered legacy expiry.
 */
public final class NativeHeadFrame4752 {
    public static final long LEGACY_OWNERSHIP_EXPIRE_TIME = 4102401600L;

    private NativeHeadFrame4752() {
    }

    /** Copy material DTOs, then append missing persisted frame IDs in unsigned order. */
    public static List<Material> materialView(Iterable<Material> materials, IntSet ownedFrameIds,
            ExcelMap<ItemExcel> itemConfig) {
        Objects.requireNonNull(materials, "materials");
        Objects.requireNonNull(ownedFrameIds, "ownedFrameIds");
        Objects.requireNonNull(itemConfig, "itemConfig");
        List<Material> result = new ArrayList<>();
        IntSet presentFrames = new IntOpenHashSet();

        for (Material material : materials) {
            Objects.requireNonNull(material, "material");
            int itemId = material.getTid();
            ItemExcel item = itemConfig.get(itemId);
            if (item != null && item.getItemSubType() == ItemSubType.HeadIconFrame) {
                if (!presentFrames.add(itemId)) {
                    throw invalid(itemId, "duplicate actual material entry");
                }
                result.add(withMaterialExpiry(material, item));
            } else {
                result.add(material.clone());
            }
        }

        int[] ownedIds = ownedFrameIds.toIntArray();
        IntArrays.quickSort(ownedIds, Integer::compareUnsigned);
        for (int itemId : ownedIds) {
            requireFrameItem(itemId, itemConfig.get(itemId));
            if (presentFrames.add(itemId)) {
                result.add(Material.newInstance().setTid(itemId).setNum(1)
                        .setExpireTime(LEGACY_OWNERSHIP_EXPIRE_TIME));
            }
        }
        return result;
    }

    /** Return a copy so caller-owned DTO references never receive a new expiry. */
    public static Material withMaterialExpiry(Material material, ItemExcel itemConfig) {
        Objects.requireNonNull(material, "material");
        int itemId = material.getTid();
        requireFrameItem(itemId, itemConfig);
        if (material.getNum() != 1) {
            throw invalid(itemId, "actual material count conflicts with frame ownership: "
                    + Integer.toUnsignedString(material.getNum()));
        }
        return material.clone().setExpireTime(LEGACY_OWNERSHIP_EXPIRE_TIME);
    }

    /** Preserve the selected ID; selection alone never creates inventory ownership. */
    public static HeadIconFrameInfo selectedFrameInfo(int itemId, ExcelMap<ItemExcel> itemConfig) {
        Objects.requireNonNull(itemConfig, "itemConfig");
        HeadIconFrameInfo result = HeadIconFrameInfo.newInstance().setHeadIconFrameId(itemId);
        if (itemId != 0) {
            requireFrameItem(itemId, itemConfig.get(itemId));
            result.setHeadFrameExpireTime(LEGACY_OWNERSHIP_EXPIRE_TIME);
        }
        return result;
    }

    private static void requireFrameItem(int itemId, ItemExcel itemConfig) {
        if (itemId == 0 || itemConfig == null || itemConfig.getId() != itemId
                || itemConfig.getItemSubType() != ItemSubType.HeadIconFrame
                || itemConfig.getItemMainType() != ItemMainType.Usable || itemConfig.getPileLimit() != 1) {
            throw invalid(itemId, "requires configured Usable/HeadIconFrame with PileLimit 1");
        }
    }

    private static UnsupportedOperationException invalid(int itemId, String reason) {
        return new UnsupportedOperationException("4.7.52 head frame " + Integer.toUnsignedString(itemId)
                + ": " + reason);
    }
}
