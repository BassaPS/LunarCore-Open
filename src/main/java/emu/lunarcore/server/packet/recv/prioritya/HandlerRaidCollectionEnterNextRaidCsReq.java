package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_RAID_COLLECTION_ENTER_NEXT_RAID_CS_REQ)
public class HandlerRaidCollectionEnterNextRaidCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityA4752.parseEnterNextCollectionRaidReq(data);
        var player = session.getPlayer();
        int ret = player.getPriorityAManager().enterNextCollectionRaid(req.raidId(), req.worldLevel());
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_RAID_COLLECTION_ENTER_NEXT_RAID_SC_RSP,
                NativePriorityA4752.raidCollectionEnterNextRaidRsp(ret, req.raidId(), req.worldLevel(), player)));
    }
}
