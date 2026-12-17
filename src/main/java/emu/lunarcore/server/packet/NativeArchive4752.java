package emu.lunarcore.server.packet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import emu.lunarcore.proto.GetArchiveDataScRspOuterClass.GetArchiveDataScRsp;
import us.hebi.quickbuf.ProtoSink;

/** Current beta archive wire, preserving the existing archive DTO population and public APIs. */
public final class NativeArchive4752 {
    private NativeArchive4752() { }

    public static byte[] encode(GetArchiveDataScRsp data) {
        if (data.hasArchiveData()) {
            var archive = data.getArchiveData();
            if (archive.getGLHNOAKHHPD().length() != 0 || archive.getOOICHLFIHLF().length() != 0)
                throw new UnsupportedOperationException("Legacy opaque archive lists have no verified native mapping");
        }
        return message(out -> {
            if (data.hasRetcode()) out.writeUInt32(4, data.getRetcode());
            if (!data.hasArchiveData()) return;
            var archive = data.getArchiveData();
            byte[] body = message(child -> {
                for (var monster : archive.getMonsterList()) {
                    byte[] monsterBody = message(item -> {
                        if (monster.hasMonsterId()) item.writeUInt32(1, monster.getMonsterId());
                        if (monster.hasNum()) item.writeUInt32(9, monster.getNum());
                    });
                    bytes(child, 2, monsterBody);
                }
                if (archive.getArchiveEquipmentIdList().length() > 0) {
                    child.writeUInt32NoTag(34);
                    child.writePackedUInt32NoTag(archive.getArchiveEquipmentIdList());
                }
                for (var relic : archive.getRelicList()) {
                    byte[] relicBody = message(item -> {
                        if (relic.hasRelicId()) item.writeUInt32(3, relic.getRelicId());
                        if (relic.hasSlot()) item.writeUInt32(4, relic.getSlot());
                    });
                    bytes(child, 7, relicBody);
                }
            });
            bytes(out, 10, body);
        });
    }

    @FunctionalInterface private interface Body { void write(ProtoSink out) throws IOException; }
    private static byte[] message(Body body) {
        var bytes = new ByteArrayOutputStream();
        try { body.write(ProtoSink.newInstance(bytes)); }
        catch (IOException failure) { throw new IllegalStateException("Could not encode native archive", failure); }
        return bytes.toByteArray();
    }
    private static void bytes(ProtoSink out, int field, byte[] body) throws IOException {
        out.writeUInt32NoTag((field << 3) | 2);
        out.writeUInt32NoTag(body.length);
        out.writeRawBytes(body);
    }
}
