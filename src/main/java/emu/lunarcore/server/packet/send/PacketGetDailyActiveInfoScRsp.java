package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeActivity4752;

public class PacketGetDailyActiveInfoScRsp extends BasePacket {

    public PacketGetDailyActiveInfoScRsp(Player target) {
        super(CmdId.GetDailyActiveInfoScRsp);
        this.setData(NativeActivity4752.encodeDailyActiveInfoScRsp(target));
    }
}
