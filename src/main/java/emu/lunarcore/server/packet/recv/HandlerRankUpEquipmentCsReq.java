package emu.lunarcore.server.packet.recv;

import java.util.ArrayList;
import java.util.List;

import emu.lunarcore.data.common.ItemParam;
import emu.lunarcore.proto.ItemCostOuterClass.ItemCost;
import emu.lunarcore.proto.RankUpEquipmentCsReqOuterClass.RankUpEquipmentCsReq;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.send.PacketRankUpEquipmentScRsp;

@Opcodes(CmdId.RankUpEquipmentCsReq)
public class HandlerRankUpEquipmentCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = RankUpEquipmentCsReq.parseFrom(data);

        List<ItemParam> items = new ArrayList<>(req.getItemCostList().getItemList().length());
        for (ItemCost cost : req.getItemCostList().getItemList()) {
            if (cost.hasBlindBoxPetUid()) {
                session.send(PacketRankUpEquipmentScRsp.unsupportedCost());
                return;
            }
            items.add(new ItemParam(cost));
        }

        boolean success = session.getServer().getInventoryService().rankUpEquipment(session.getPlayer(), req.getEquipmentUniqueId(), items);
        if (success) session.send(CmdId.RankUpEquipmentScRsp);
        else session.send(PacketRankUpEquipmentScRsp.failure());
    }

}
