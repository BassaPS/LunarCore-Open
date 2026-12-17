package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeGameplay4752;

public class PacketGetPlayerBoardDataScRsp extends BasePacket {

    public PacketGetPlayerBoardDataScRsp(Player player) {
        super(CmdId.GetPlayerBoardDataScRsp);
        this.setData(NativeGameplay4752.encodeGetPlayerBoardDataScRsp(player));
    }
}
