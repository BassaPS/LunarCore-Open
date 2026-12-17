package emu.lunarcore.server.packet.send;

import java.io.IOException;

import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import us.hebi.quickbuf.ProtoSink;

/** Native 4.7.52 failure boundary; the existing successful empty reply is retained. */
public final class PacketRankUpEquipmentScRsp extends BasePacket {
    private static final int RETCODE_FIELD = 12;

    private PacketRankUpEquipmentScRsp() {
        super(CmdId.RankUpEquipmentScRsp);
        byte[] data = new byte[ProtoSink.computeUInt32Size(RETCODE_FIELD, 1)];
        ProtoSink output = ProtoSink.newInstance(data, 0, data.length);
        try {
            output.writeUInt32(RETCODE_FIELD, 1);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native equipment rank failure", e);
        }
        output.checkNoSpaceLeft();
        this.setData(data);
    }

    public static PacketRankUpEquipmentScRsp unsupportedCost() {
        return failure();
    }

    public static PacketRankUpEquipmentScRsp failure() {
        return new PacketRankUpEquipmentScRsp();
    }
}
