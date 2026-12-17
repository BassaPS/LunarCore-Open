package emu.lunarcore.server.packet.send;

import java.util.Collection;

import emu.lunarcore.game.chat.ChatMessage;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeFriendChat4752;

public class PacketGetPrivateChatHistoryScRsp extends BasePacket {

    public PacketGetPrivateChatHistoryScRsp(int targetUid, Collection<ChatMessage> messages) {
        this(0, targetUid, messages);
    }

    public PacketGetPrivateChatHistoryScRsp(int contactSide, int targetSide, Collection<ChatMessage> messages) {
        super(CmdId.GetPrivateChatHistoryScRsp);
        this.setData(NativeFriendChat4752.encodeGetPrivateChatHistoryScRsp(contactSide, targetSide, messages));
    }
}
