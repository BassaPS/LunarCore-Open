package emu.lunarcore.server.packet.recv.misc;

import emu.lunarcore.game.misc.NativeMisc4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeMisc4752.CMD_BATCH_RANK_UP_EQUIPMENT_CS_REQ)
public class HandlerBatchRankUpEquipmentCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var entries = NativeMisc4752.parseBatchRankUp(data);
        int ret = session.getPlayer().getMiscSystemsManager().batchRankUpEquipment(entries);
        session.send(NativeMisc4752.packet(NativeMisc4752.CMD_BATCH_RANK_UP_EQUIPMENT_SC_RSP, NativeMisc4752.batchRankUpEquipmentRsp(ret)));
    }
}
