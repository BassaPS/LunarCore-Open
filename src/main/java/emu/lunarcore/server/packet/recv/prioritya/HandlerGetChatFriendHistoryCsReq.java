package emu.lunarcore.server.packet.recv.prioritya;

import java.util.LinkedHashMap;

import emu.lunarcore.GameConstants;
import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_GET_CHAT_FRIEND_HISTORY_CS_REQ)
public class HandlerGetChatFriendHistoryCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) {
        var history = new LinkedHashMap<>(session.getPlayer().getPriorityAManager().getChatFriendHistory());
        history.putIfAbsent(GameConstants.SERVER_CONSOLE_UID, System.currentTimeMillis() / 1000L);
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_GET_CHAT_FRIEND_HISTORY_SC_RSP,
                NativePriorityA4752.getChatFriendHistoryRsp(0, history)));
    }
}
