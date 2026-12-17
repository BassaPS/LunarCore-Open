package emu.lunarcore.server.packet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import emu.lunarcore.proto.StartCocoonStageScRspOuterClass.StartCocoonStageScRsp;
import emu.lunarcore.proto.QuickStartCocoonStageScRspOuterClass.QuickStartCocoonStageScRsp;
import emu.lunarcore.proto.GetFarmStageGachaInfoScRspOuterClass.GetFarmStageGachaInfoScRsp;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;
import us.hebi.quickbuf.RepeatedInt;

/** Current native farm boundary; battle construction, costs and rewards stay in BattleService.
 * Exact M7H445ac346 names/metadata match native descriptor706226cbfc71d8b871576223972d8447c37d32483a517f0e9d51ca84e397ecf3.
 */
public final class NativeCocoon4752 {
    private NativeCocoon4752() { }
    public record Request(int cocoonId, int worldLevel, int wave, int propEntityId) { }

    public static Request parse(byte[] bytes, boolean quick) throws IOException {
        var input = ProtoSource.newInstance(bytes);
        int cocoon = 0, world = 0, wave = 0, prop = 0;
        for (int tag; (tag = input.readTag()) != 0;) {
            if (tag == (quick ? 104 : 120)) cocoon = input.readUInt32();
            else if (tag == (quick ? 64 : 72)) world = input.readUInt32();
            else if (tag == (quick ? 88 : 32)) wave = input.readUInt32();
            else if (!quick && tag == 96) prop = input.readUInt32();
            else skip(input, tag);
        }
        return new Request(cocoon, world, wave, prop);
    }

    @FunctionalInterface
    private interface Body { void write(ProtoSink out) throws IOException; }
    private static byte[] message(Body body) {
        var bytes = new ByteArrayOutputStream();
        try { body.write(ProtoSink.newInstance(bytes)); }
        catch (IOException failure) { throw new IllegalStateException("Could not encode native cocoon response", failure); }
        return bytes.toByteArray();
    }

    public static byte[] encode(StartCocoonStageScRsp data) {
        return message(out -> {
            if (data.hasRetcode()) out.writeUInt32(2, data.getRetcode());
            if (data.hasBattleInfo()) out.writeMessage(4, data.getBattleInfo());
            if (data.hasPropEntityId()) out.writeUInt32(7, data.getPropEntityId());
            if (data.hasWave()) out.writeUInt32(10, data.getWave());
            if (data.hasCocoonId()) out.writeUInt32(13, data.getCocoonId());
        });
    }

    public static byte[] encode(QuickStartCocoonStageScRsp data) {
        if (data.hasWaveCount())
            throw new UnsupportedOperationException("Legacy quick-start wave_count response has no native equivalent; use wave");
        return message(out -> {
            if (data.hasCocoonId()) out.writeUInt32(1, data.getCocoonId());
            if (data.hasBattleInfo()) out.writeMessage(2, data.getBattleInfo());
            if (data.hasRetcode()) out.writeUInt32(3, data.getRetcode());
            if (data.hasWave()) out.writeUInt32(10, data.getWave());
        });
    }

    public static RepeatedInt parseFarmIds(byte[] bytes) throws IOException {
        var input = ProtoSource.newInstance(bytes);
        var ids = RepeatedInt.newEmptyInstance();
        for (int tag; (tag = input.readTag()) != 0;) {
            if (tag == 80) ids.add(input.readUInt32());
            else if (tag == 82) {
                int length = input.readLength();
                if (length > 65536) throw new IOException("Farm ID list exceeds size limit");
                int oldLimit = input.pushLimit(length);
                try { while (!input.isAtEnd()) ids.add(input.readUInt32()); }
                finally { input.popLimit(oldLimit); }
            } else skip(input, tag);
        }
        return ids;
    }

    public static byte[] encode(GetFarmStageGachaInfoScRsp data) {
        return message(out -> {
            for (var item : data.getFarmStageGachaInfoList()) {
                byte[] body = message(child -> {
                    if (item.hasGachaId()) child.writeUInt32(2, item.getGachaId());
                    if (item.hasEndTime()) child.writeInt64(6, item.getEndTime());
                    if (item.hasBeginTime()) child.writeInt64(13, item.getBeginTime());
                });
                out.writeUInt32NoTag((5 << 3) | 2);
                out.writeUInt32NoTag(body.length);
                out.writeRawBytes(body);
            }
            if (data.hasRetcode()) out.writeUInt32(10, data.getRetcode());
        });
    }

    private static void skip(ProtoSource input, int tag) throws IOException {
        if (!input.skipField(tag)) throw new IOException("Unexpected cocoon end group");
    }
}
