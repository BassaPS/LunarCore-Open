package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeFriendChat4752;

public class PacketGetFriendLoginInfoScRsp extends BasePacket {

    public PacketGetFriendLoginInfoScRsp(Player player) {
        super(CmdId.GetFriendLoginInfoScRsp);
        this.setData(NativeFriendChat4752.encodeGetFriendLoginInfoScRsp(player));
    }
}
