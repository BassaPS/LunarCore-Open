package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_SET_IS_DISPLAY_AVATAR_INFO_CS_REQ)
public class HandlerSetIsDisplayAvatarInfoCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        boolean display = NativePriorityA4752.parseBool(data, 13);
        boolean saved = session.getPlayer().getPriorityAManager().setDisplayAvatarInfo(display);
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_SET_IS_DISPLAY_AVATAR_INFO_SC_RSP,
                NativePriorityA4752.setIsDisplayAvatarInfoRsp(0, saved)));
    }
}
