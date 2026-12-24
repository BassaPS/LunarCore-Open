package emu.lunarcore.server.packet;

import java.io.IOException;
import java.util.function.IntPredicate;

import emu.lunarcore.proto.DoGachaScRspOuterClass.DoGachaScRsp;
import emu.lunarcore.proto.GachaInfoOuterClass.GachaInfo;
import emu.lunarcore.proto.GachaItemOuterClass.GachaItem;
import emu.lunarcore.proto.GetGachaInfoScRspOuterClass.GetGachaInfoScRsp;
import us.hebi.quickbuf.ProtoMessage;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.RepeatedInt;

/** Native output only: banner configuration, costs, RNG, pity and inventory stay in GachaService. */
public final class NativeGacha4752 {
    private NativeGacha4752() {
    }

    public static byte[] encode(GetGachaInfoScRsp data) {
        return encode(data, id -> true);
    }

    public static byte[] encode(GetGachaInfoScRsp data, IntPredicate available) {
        // 4.8.51 GetGachaInfoScRsp (1901): gacha_random=6, gacha_info_list=12, retcode=15
        int size = 0;
        for (GachaInfo banner : data.getGachaInfoList()) {
            if (available.test(banner.getGachaId())) size = Math.addExact(size, messageSize(12, bannerSize(banner)));
        }
        if (data.hasGachaRandom()) size = Math.addExact(size, ProtoSink.computeUInt32Size(6, data.getGachaRandom()));
        if (data.hasRetcode()) size = Math.addExact(size, ProtoSink.computeUInt32Size(15, data.getRetcode()));
        byte[] bytes = new byte[size];
        ProtoSink output = ProtoSink.newInstance(bytes, 0, size);
        try {
            for (GachaInfo banner : data.getGachaInfoList()) {
                if (!available.test(banner.getGachaId())) continue;
                header(output, 12, bannerSize(banner));
                writeBanner(output, banner);
            }
            if (data.hasGachaRandom()) output.writeUInt32(6, data.getGachaRandom());
            if (data.hasRetcode()) output.writeUInt32(15, data.getRetcode());
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native gacha banner list", e);
        }
        output.checkNoSpaceLeft();
        return bytes;
    }

    public static byte[] encode(DoGachaScRsp data) {
        // 4.8.51 DoGacha (1988): gacha_id=3, gacha_item_list=7, gacha_num=8, retcode=13
        int size = 0;
        for (GachaItem item : data.getGachaItemList()) size = Math.addExact(size, messageSize(7, item.getSerializedSize()));
        if (data.hasGachaId()) size = Math.addExact(size, ProtoSink.computeUInt32Size(3, data.getGachaId()));
        if (data.hasGachaNum()) size = Math.addExact(size, ProtoSink.computeUInt32Size(8, data.getGachaNum()));
        if (data.hasRetcode()) size = Math.addExact(size, ProtoSink.computeUInt32Size(13, data.getRetcode()));
        byte[] bytes = new byte[size];
        ProtoSink output = ProtoSink.newInstance(bytes, 0, size);
        try {
            for (GachaItem item : data.getGachaItemList()) writeMessage(output, 7, item);
            if (data.hasGachaId()) output.writeUInt32(3, data.getGachaId());
            if (data.hasGachaNum()) output.writeUInt32(8, data.getGachaNum());
            if (data.hasRetcode()) output.writeUInt32(13, data.getRetcode());
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native gacha draw", e);
        }
        output.checkNoSpaceLeft();
        return bytes;
    }

    private static int bannerSize(GachaInfo banner) {
        if (banner.getPIAIMLOHFGF().length() != 0) {
            throw new UnsupportedOperationException("4.7.52 legacy gacha PIAIMLOHFGF has no verified native field");
        }
        // 4.8.51 GachaInfo: gacha_id=3, history_url=4, up_info=7, detail_url=8, featured=9, end_time=11, gacha_ceiling=12, begin_time=15
        int size = 0;
        if (banner.hasEndTime()) size = Math.addExact(size, ProtoSink.computeInt64Size(11, banner.getEndTime()));
        size = Math.addExact(size, packedSize(7, banner.getUpInfo()));
        size = Math.addExact(size, packedSize(9, banner.getFeatured()));
        if (banner.hasHistoryUrl()) size = Math.addExact(size, ProtoSink.computeStringSize(4, banner.getHistoryUrl()));
        if (banner.hasGachaCeiling()) size = Math.addExact(size, messageSize(12, banner.getGachaCeiling().getSerializedSize()));
        if (banner.hasBeginTime()) size = Math.addExact(size, ProtoSink.computeInt64Size(15, banner.getBeginTime()));
        if (banner.hasDetailUrl()) size = Math.addExact(size, ProtoSink.computeStringSize(8, banner.getDetailUrl()));
        if (banner.hasGachaId()) size = Math.addExact(size, ProtoSink.computeUInt32Size(3, banner.getGachaId()));
        return size;
    }

    private static void writeBanner(ProtoSink output, GachaInfo banner) throws IOException {
        if (banner.hasEndTime()) output.writeInt64(11, banner.getEndTime());
        writePacked(output, 7, banner.getUpInfo());
        writePacked(output, 9, banner.getFeatured());
        if (banner.hasHistoryUrl()) output.writeString(4, banner.getHistoryUrl());
        if (banner.hasGachaCeiling()) writeMessage(output, 12, banner.getGachaCeiling());
        if (banner.hasBeginTime()) output.writeInt64(15, banner.getBeginTime());
        if (banner.hasDetailUrl()) output.writeString(8, banner.getDetailUrl());
        if (banner.hasGachaId()) output.writeUInt32(3, banner.getGachaId());
    }

    private static int packedBodySize(RepeatedInt values) {
        int size = 0;
        for (int value : values) size = Math.addExact(size, ProtoSink.computeUInt32SizeNoTag(value));
        return size;
    }

    private static int packedSize(int field, RepeatedInt values) {
        return values.length() == 0 ? 0 : messageSize(field, packedBodySize(values));
    }

    private static void writePacked(ProtoSink output, int field, RepeatedInt values) throws IOException {
        if (values.length() == 0) return;
        header(output, field, packedBodySize(values));
        for (int value : values) output.writeUInt32NoTag(value);
    }

    private static int messageSize(int field, int size) {
        return Math.addExact(ProtoSink.computeTagSize(field), Math.addExact(ProtoSink.computeUInt32SizeNoTag(size), size));
    }

    private static void writeMessage(ProtoSink output, int field, ProtoMessage<?> value) throws IOException {
        header(output, field, value.getSerializedSize());
        value.writeTo(output);
    }

    private static void header(ProtoSink output, int field, int size) throws IOException {
        output.writeUInt32NoTag((field << 3) | 2);
        output.writeUInt32NoTag(size);
    }
}
