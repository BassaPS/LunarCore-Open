package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.friends.FriendList;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeFriendChat4752;

public class PacketGetFriendListInfoScRsp extends BasePacket {

    public PacketGetFriendListInfoScRsp(FriendList friendList) {
        super(CmdId.GetFriendListInfoScRsp);
        this.setData(NativeFriendChat4752.encodeGetFriendListInfoScRsp(friendList));
    }
}
