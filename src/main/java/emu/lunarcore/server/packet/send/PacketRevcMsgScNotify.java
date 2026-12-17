package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.chat.ChatMessage;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeFriendChat4752;

public class PacketRevcMsgScNotify extends BasePacket {

    public PacketRevcMsgScNotify(ChatMessage message) {
        this(message.getToUid(), message);
    }

    public PacketRevcMsgScNotify(int sourceUid, ChatMessage message) {
        super(CmdId.RevcMsgScNotify);
        this.setData(NativeFriendChat4752.encodeRevcMsgScNotify(sourceUid, message));
    }
}
