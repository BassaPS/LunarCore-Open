package emu.lunarcore.server.packet.recv.prioritya;

import java.util.LinkedHashSet;

import emu.lunarcore.GameConstants;
import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_GET_LOGIN_CHAT_INFO_CS_REQ)
public class HandlerGetLoginChatInfoCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) {
        var uids = new LinkedHashSet<>(session.getPlayer().getPriorityAManager().getChatFriendHistory().keySet());
        uids.add(GameConstants.SERVER_CONSOLE_UID);
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_GET_LOGIN_CHAT_INFO_SC_RSP,
                NativePriorityA4752.getLoginChatInfoRsp(0, uids)));
    }
}
