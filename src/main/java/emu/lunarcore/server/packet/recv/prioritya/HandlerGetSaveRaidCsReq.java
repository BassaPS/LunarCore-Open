package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_GET_SAVE_RAID_CS_REQ)
public class HandlerGetSaveRaidCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityA4752.parseGetSaveRaidReq(data);
        var state = session.getPlayer().getPriorityAManager().getSaveRaid(req.raidId(), req.worldLevel());
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_GET_SAVE_RAID_SC_RSP,
                NativePriorityA4752.getSaveRaidRsp(state == null ? 1 : 0, state)));
    }
}
