package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_DELETE_BLACKLIST_CS_REQ)
public class HandlerDeleteBlacklistCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int uid = NativePriorityA4752.parseUInt32(data, 14);
        int ret = session.getPlayer().getPriorityAManager().deleteBlacklist(uid);
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_DELETE_BLACKLIST_SC_RSP,
                NativePriorityA4752.deleteBlacklistRsp(ret, uid)));
    }
}
