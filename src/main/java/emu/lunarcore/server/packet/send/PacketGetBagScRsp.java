package emu.lunarcore.server.packet.send;

import emu.lunarcore.data.GameData;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.inventory.tabs.InventoryTab;
import emu.lunarcore.game.inventory.tabs.InventoryTabType;
import emu.lunarcore.proto.GetBagScRspOuterClass.GetBagScRsp;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeHeadFrame4752;

public class PacketGetBagScRsp extends BasePacket {

    public PacketGetBagScRsp(GameSession session) {
        super(CmdId.GetBagScRsp);

        var data = GetBagScRsp.newInstance();

        InventoryTab tabMaterial = session.getPlayer().getInventory().getTab(InventoryTabType.MATERIAL);
        for (GameItem item : tabMaterial) {
            data.addMaterialList(item.toMaterialProto());
        }

        var materialView = NativeHeadFrame4752.materialView(data.getMaterialList(),
                session.getPlayer().getUnlocks().getHeadIconFrames(), GameData.getItemExcelMap());
        it.unimi.dsi.fastutil.ints.IntSet seenTids = new it.unimi.dsi.fastutil.ints.IntOpenHashSet();
        data.clearMaterialList();
        for (var material : materialView) {
            seenTids.add(material.getTid());
            data.addMaterialList(material);
        }
        for (int outfitItemId : session.getPlayer().getUnlocks().getPlayerOutfits()) {
            if (outfitItemId > 0 && seenTids.add(outfitItemId)) {
                data.addMaterialList(emu.lunarcore.proto.MaterialOuterClass.Material.newInstance()
                        .setTid(outfitItemId)
                        .setNum(1));
            }
        }

        InventoryTab tabRelic = session.getPlayer().getInventory().getTab(InventoryTabType.RELIC);
        for (GameItem item : tabRelic) {
            data.addRelicList(item.toRelicProto());
        }

        InventoryTab tabEquipment = session.getPlayer().getInventory().getTab(InventoryTabType.EQUIPMENT);
        for (GameItem item : tabEquipment) {
            data.addEquipmentList(item.toEquipmentProto());
        }

        /*
        for (int item : session.getPlayer().getUnlocks().getPets()) {
            int petId = GameData.getPetItemId(item);
            data.addPetList(petId);
        }
        */

        this.setData(data);
    }
}
