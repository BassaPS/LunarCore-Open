package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_SET_FRIEND_REMARK_NAME_CS_REQ)
public class HandlerSetFriendRemarkNameCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityA4752.parseFriendRemarkReq(data);
        int ret = session.getPlayer().getPriorityAManager().setFriendRemarkName(req.uid(), req.remark());
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_SET_FRIEND_REMARK_NAME_SC_RSP,
                NativePriorityA4752.setFriendRemarkNameRsp(ret, req.uid(), req.remark())));
    }
}
