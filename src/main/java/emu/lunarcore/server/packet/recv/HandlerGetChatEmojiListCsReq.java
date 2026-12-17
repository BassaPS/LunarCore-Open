package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(CmdId.GetChatEmojiListCsReq)
public class HandlerGetChatEmojiListCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) {
        var emojis = session.getPlayer().getPriorityAManager().getMarkedEmojis();
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_GET_CHAT_EMOJI_LIST_SC_RSP,
                NativePriorityA4752.getChatEmojiListRsp(0, emojis)));
    }
}
