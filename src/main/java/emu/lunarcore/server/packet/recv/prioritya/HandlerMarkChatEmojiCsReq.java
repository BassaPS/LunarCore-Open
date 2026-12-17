package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_MARK_CHAT_EMOJI_CS_REQ)
public class HandlerMarkChatEmojiCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityA4752.parseMarkChatEmojiReq(data);
        int ret = session.getPlayer().getPriorityAManager().markChatEmoji(req.emojiId(), req.marked());
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_MARK_CHAT_EMOJI_SC_RSP,
                NativePriorityA4752.markChatEmojiRsp(ret, req.emojiId(), req.marked())));
    }
}
