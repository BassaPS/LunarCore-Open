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
        // 4.8.51 GetArchiveDataScRsp (2301): archive_data=4, retcode=8
        // 4.8.51 ArchiveData: monster_list=3 (GKIDLFGHOPP: num=2, id=9), equip=10, relic=12 (GJPOKDFLDBJ: id=1, type=9)
        return message(out -> {
            if (data.hasRetcode()) out.writeUInt32(8, data.getRetcode());
            if (!data.hasArchiveData()) return;
            var archive = data.getArchiveData();
            byte[] body = message(child -> {
                for (var monster : archive.getMonsterList()) {
                    byte[] monsterBody = message(item -> {
                        if (monster.hasNum()) item.writeUInt32(2, monster.getNum());
                        if (monster.hasMonsterId()) item.writeUInt32(9, monster.getMonsterId());
                    });
                    bytes(child, 3, monsterBody);
                }
                if (archive.getArchiveEquipmentIdList().length() > 0) {
                    child.writeUInt32NoTag((10 << 3) | 2);
                    child.writePackedUInt32NoTag(archive.getArchiveEquipmentIdList());
                }
                for (var relic : archive.getRelicList()) {
                    byte[] relicBody = message(item -> {
                        if (relic.hasRelicId()) item.writeUInt32(1, relic.getRelicId());
                        if (relic.hasSlot()) item.writeUInt32(9, relic.getSlot());
                    });
                    bytes(child, 12, relicBody);
                }
            });
            bytes(out, 4, body);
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
