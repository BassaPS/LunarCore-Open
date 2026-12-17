package emu.lunarcore.server.packet.send;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import us.hebi.quickbuf.ProtoSink;

/**
 * 4.7.54 native wire format for ClientDownloadDataScNotify (CmdId 97 / NPGNDMDNPEM):
 *   NPGNDMDNPEM { LOKBAGIKJHB data = 1; }
 *   LOKBAGIKJHB { uint32 version = 1; int64 time = 2; bytes data = 3; uint32 channel_id = 4; }
 */
public class PacketClientDownloadDataScNotify extends BasePacket {
    private static final AtomicInteger VERSION_SEQ = new AtomicInteger(1);

    public PacketClientDownloadDataScNotify(String luaScript) {
        this(VERSION_SEQ.getAndIncrement(), System.currentTimeMillis() / 1000L, luaScript);
    }

    public PacketClientDownloadDataScNotify(int version, long epochSeconds, String luaScript) {
        super(CmdId.ClientDownloadDataScNotify);
        byte[] luaBytes = luaScript == null ? new byte[0] : luaScript.getBytes(StandardCharsets.UTF_8);
        try {
            this.setData(encodePayload(version, epochSeconds, luaBytes));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to encode ClientDownloadDataScNotify", e);
        }
    }

    public static byte[] encodePayload(int version, long epochSeconds, byte[] luaBytes) throws IOException {
        byte[] payload = luaBytes == null ? new byte[0] : luaBytes;
        int innerSize = 0;
        if (version != 0) {
            innerSize += ProtoSink.computeUInt32SizeNoTag((1 << 3))
                    + ProtoSink.computeUInt32SizeNoTag(version);
        }
        if (epochSeconds != 0L) {
            innerSize += ProtoSink.computeUInt32SizeNoTag((2 << 3))
                    + ProtoSink.computeUInt64SizeNoTag(epochSeconds);
        }
        if (payload.length > 0) {
            innerSize += ProtoSink.computeUInt32SizeNoTag((3 << 3) | 2)
                    + ProtoSink.computeUInt32SizeNoTag(payload.length)
                    + payload.length;
        }

        int outerSize = ProtoSink.computeUInt32SizeNoTag((1 << 3) | 2)
                + ProtoSink.computeUInt32SizeNoTag(innerSize)
                + innerSize;

        byte[] out = new byte[outerSize];
        ProtoSink sink = ProtoSink.newInstance(out, 0, out.length);
        sink.writeUInt32NoTag((1 << 3) | 2);
        sink.writeUInt32NoTag(innerSize);
        if (version != 0) {
            sink.writeUInt32NoTag(1 << 3);
            sink.writeUInt32NoTag(version);
        }
        if (epochSeconds != 0L) {
            sink.writeUInt32NoTag(2 << 3);
            sink.writeUInt64NoTag(epochSeconds);
        }
        if (payload.length > 0) {
            sink.writeUInt32NoTag((3 << 3) | 2);
            sink.writeUInt32NoTag(payload.length);
            sink.writeRawBytes(payload);
        }
        return out;
    }
}
