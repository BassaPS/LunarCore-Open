package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_BATCH_MARK_CHAT_EMOJI_CS_REQ)
public class HandlerBatchMarkChatEmojiCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var ids = NativePriorityA4752.parseUIntList(data, 14);
        var saved = session.getPlayer().getPriorityAManager().batchMarkChatEmoji(ids);
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_BATCH_MARK_CHAT_EMOJI_SC_RSP,
                NativePriorityA4752.batchMarkChatEmojiRsp(0, saved)));
    }
}
