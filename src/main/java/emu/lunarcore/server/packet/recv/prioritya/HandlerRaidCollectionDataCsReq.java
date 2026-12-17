package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_RAID_COLLECTION_DATA_CS_REQ)
public class HandlerRaidCollectionDataCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) {
        var cleared = session.getPlayer().getPriorityAManager().getRaidCollectionClearedIds();
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_RAID_COLLECTION_DATA_SC_RSP,
                NativePriorityA4752.raidCollectionDataRsp(0, cleared)));
    }
}
