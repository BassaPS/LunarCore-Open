package emu.lunarcore.server.packet.send;

import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeGameplay4752;

public class PacketSelectChatBubbleScRsp extends BasePacket {

    public PacketSelectChatBubbleScRsp() {
        super(CmdId.SelectChatBubbleScRsp);
        this.setData(NativeGameplay4752.encodeSelectChatBubbleScRsp(1, 0, 0));
    }

    public PacketSelectChatBubbleScRsp(int bubbleId) {
        this(bubbleId, bubbleId);
    }

    public PacketSelectChatBubbleScRsp(int prevBubbleId, int bubbleId) {
        super(CmdId.SelectChatBubbleScRsp);
        this.setData(NativeGameplay4752.encodeSelectChatBubbleScRsp(0, prevBubbleId, bubbleId));
    }
}
