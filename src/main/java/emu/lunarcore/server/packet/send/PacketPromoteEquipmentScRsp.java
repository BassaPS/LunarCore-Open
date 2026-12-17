package emu.lunarcore.server.packet.send;

import java.io.IOException;

import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import us.hebi.quickbuf.ProtoSink;

/** Native promotion failure; successful responses retain the existing empty body. */
public final class PacketPromoteEquipmentScRsp extends BasePacket {
    private static final int RETCODE_FIELD = 4;

    private PacketPromoteEquipmentScRsp() {
        super(CmdId.PromoteEquipmentScRsp);
        byte[] data = new byte[ProtoSink.computeUInt32Size(RETCODE_FIELD, 1)];
        ProtoSink output = ProtoSink.newInstance(data, 0, data.length);
        try {
            output.writeUInt32(RETCODE_FIELD, 1);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native equipment promotion failure", e);
        }
        output.checkNoSpaceLeft();
        this.setData(data);
    }

    public static PacketPromoteEquipmentScRsp failure() {
        return new PacketPromoteEquipmentScRsp();
    }
}
