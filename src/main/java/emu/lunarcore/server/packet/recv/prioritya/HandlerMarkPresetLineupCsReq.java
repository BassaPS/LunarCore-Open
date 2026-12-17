package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_MARK_PRESET_LINEUP_CS_REQ)
public class HandlerMarkPresetLineupCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityA4752.parseMarkPresetLineupReq(data);
        int ret = session.getPlayer().getPriorityAManager().markPresetLineup(req.index(), req.favourite());
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_MARK_PRESET_LINEUP_SC_RSP,
                NativePriorityA4752.markPresetLineupRsp(ret, req.index(), req.favourite())));
    }
}
