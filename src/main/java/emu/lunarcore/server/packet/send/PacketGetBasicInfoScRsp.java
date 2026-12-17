package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeBasicInfo4752;

public class PacketGetBasicInfoScRsp extends BasePacket {

    public PacketGetBasicInfoScRsp(Player player) {
        super(CmdId.GetBasicInfoScRsp);

        this.setData(NativeBasicInfo4752.encode(
                1,
                true,
                player.getGender().getVal(),
                0,
                player.getNextStaminaRecover() / 1000,
                player.getBirthday()));
    }
}
