package emu.lunarcore.server.packet.recv;

import emu.lunarcore.proto.PromoteEquipmentCsReqOuterClass.PromoteEquipmentCsReq;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.send.PacketPromoteEquipmentScRsp;

@Opcodes(CmdId.PromoteEquipmentCsReq)
public class HandlerPromoteEquipmentCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = PromoteEquipmentCsReq.parseFrom(data);

        boolean success = session.getServer().getInventoryService().promoteEquipment(session.getPlayer(), req.getEquipmentUniqueId());
        if (success) session.send(CmdId.PromoteEquipmentScRsp);
        else session.send(PacketPromoteEquipmentScRsp.failure());
    }

}
