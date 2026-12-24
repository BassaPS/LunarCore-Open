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
        // 4.8.51 StartCocoonStageCsReq (1415): wave=3, cocoon=4, prop=13, world=15
        // 4.8.51 StartQuickCocoonStageCsReq (1360): prop=3, world=11, cocoon=13, wave=15
        var input = ProtoSource.newInstance(bytes);
        int cocoon = 0, world = 0, wave = 0, prop = 0;
        for (int tag; (tag = input.readTag()) != 0;) {
            if (tag == ((quick ? 13 : 4) << 3)) cocoon = input.readUInt32();
            else if (tag == ((quick ? 11 : 15) << 3)) world = input.readUInt32();
            else if (tag == ((quick ? 15 : 3) << 3)) wave = input.readUInt32();
            else if (tag == ((quick ? 3 : 13) << 3)) prop = input.readUInt32();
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
        // 4.8.51 StartCocoonStageRsp (1433): wave=4, retcode=5, cocoon_id=9, battle_info=10, prop_entity_id=12
        return message(out -> {
            if (data.hasWave()) out.writeUInt32(4, data.getWave());
            if (data.hasRetcode()) out.writeUInt32(5, data.getRetcode());
            if (data.hasCocoonId()) out.writeUInt32(9, data.getCocoonId());
            if (data.hasBattleInfo()) out.writeMessage(10, data.getBattleInfo());
            if (data.hasPropEntityId()) out.writeUInt32(12, data.getPropEntityId());
        });
    }

    public static byte[] encode(QuickStartCocoonStageScRsp data) {
        if (data.hasWaveCount())
            throw new UnsupportedOperationException("Legacy quick-start wave_count response has no native equivalent; use wave");
        // 4.8.51 StartQuickCocoonStageRsp (1304): wave=2, retcode=9, battle_info=11, cocoon_id=15
        return message(out -> {
            if (data.hasWave()) out.writeUInt32(2, data.getWave());
            if (data.hasRetcode()) out.writeUInt32(9, data.getRetcode());
            if (data.hasBattleInfo()) out.writeMessage(11, data.getBattleInfo());
            if (data.hasCocoonId()) out.writeUInt32(15, data.getCocoonId());
        });
    }

    public static RepeatedInt parseFarmIds(byte[] bytes) throws IOException {
        // 4.8.51 GetFarmStageGachaInfoCsReq (1316): farm_stage_gacha_id_list = 6
        var input = ProtoSource.newInstance(bytes);
        var ids = RepeatedInt.newEmptyInstance();
        for (int tag; (tag = input.readTag()) != 0;) {
            if (tag == (6 << 3)) ids.add(input.readUInt32());
            else if (tag == ((6 << 3) | 2)) {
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
        // 4.8.51 GetFarmStageGachaInfoScRsp (1388): retcode=1, list=7 (BEDLDBOAPPM: end_time=2, begin_time=9, gacha_id=14)
        return message(out -> {
            if (data.hasRetcode()) out.writeUInt32(1, data.getRetcode());
            for (var item : data.getFarmStageGachaInfoList()) {
                byte[] body = message(child -> {
                    if (item.hasEndTime()) child.writeInt64(2, item.getEndTime());
                    if (item.hasBeginTime()) child.writeInt64(9, item.getBeginTime());
                    if (item.hasGachaId()) child.writeUInt32(14, item.getGachaId());
                });
                out.writeUInt32NoTag((7 << 3) | 2);
                out.writeUInt32NoTag(body.length);
                out.writeRawBytes(body);
            }
        });
    }

    private static void skip(ProtoSource input, int tag) throws IOException {
        if (!input.skipField(tag)) throw new IOException("Unexpected cocoon end group");
    }
}
