package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_SET_FRIEND_MARK_CS_REQ)
public class HandlerSetFriendMarkCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityA4752.parseFriendMarkReq(data);
        int ret = session.getPlayer().getPriorityAManager().setFriendMark(req.uid(), req.marked());
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_SET_FRIEND_MARK_SC_RSP,
                NativePriorityA4752.setFriendMarkRsp(ret, req.uid(), req.marked())));
    }
}
