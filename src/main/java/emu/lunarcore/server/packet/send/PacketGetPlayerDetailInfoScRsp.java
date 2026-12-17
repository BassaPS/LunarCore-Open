package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeGameplay4752;

public class PacketGetPlayerDetailInfoScRsp extends BasePacket {

    public PacketGetPlayerDetailInfoScRsp(Player player) {
        super(CmdId.GetPlayerDetailInfoScRsp);
        this.setData(NativeGameplay4752.encodeGetPlayerDetailInfoScRsp(player));
    }

    private PacketGetPlayerDetailInfoScRsp(byte[] rawData) {
        super(CmdId.GetPlayerDetailInfoScRsp);
        this.setData(rawData);
    }

    public static PacketGetPlayerDetailInfoScRsp forBot() {
        return new PacketGetPlayerDetailInfoScRsp(NativeGameplay4752.encodeBotPlayerDetailInfoScRsp());
    }
}
