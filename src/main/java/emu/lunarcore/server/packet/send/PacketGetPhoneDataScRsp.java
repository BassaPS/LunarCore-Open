package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeGameplay4752;

public class PacketGetPhoneDataScRsp extends BasePacket {

    public PacketGetPhoneDataScRsp(Player player) {
        super(CmdId.GetPhoneDataScRsp);
        this.setData(NativeGameplay4752.encodeGetPhoneDataScRsp(player));
    }
}
