package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_SET_ALLOW_OTHER_APPLY_FRIEND_CS_REQ)
public class HandlerSetAllowOtherApplyFriendCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        boolean val = NativePriorityA4752.parseBool(data, 2);
        boolean saved = session.getPlayer().getPriorityAManager().setForbidOtherApplyFriend(val);
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_SET_FORBID_OTHER_APPLY_FRIEND_SC_RSP,
                NativePriorityA4752.setForbidOtherApplyFriendRsp(0, saved)));
    }
}
