package emu.lunarcore.server.packet.send;

import emu.lunarcore.proto.ChangeLineupLeaderScRspOuterClass.ChangeLineupLeaderScRsp;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;

public class PacketChangeLineupLeaderScRsp extends BasePacket {

    public PacketChangeLineupLeaderScRsp(int slot) {
        this(slot, true);
    }

    public PacketChangeLineupLeaderScRsp(int slot, boolean accepted) {
        super(CmdId.ChangeLineupLeaderScRsp);

        var data = ChangeLineupLeaderScRsp.newInstance()
                .setSlot(slot).setRetcode(accepted ? 0 : 1);

        this.setData(data);
    }
}
