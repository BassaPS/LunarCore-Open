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
        int size = 0;
        for (GachaInfo banner : data.getGachaInfoList()) {
            if (available.test(banner.getGachaId())) size = Math.addExact(size, messageSize(4, bannerSize(banner)));
        }
        if (data.hasGachaRandom()) size = Math.addExact(size, ProtoSink.computeUInt32Size(5, data.getGachaRandom()));
        if (data.hasRetcode()) size = Math.addExact(size, ProtoSink.computeUInt32Size(10, data.getRetcode()));
        byte[] bytes = new byte[size];
        ProtoSink output = ProtoSink.newInstance(bytes, 0, size);
        try {
            for (GachaInfo banner : data.getGachaInfoList()) {
                if (!available.test(banner.getGachaId())) continue;
                header(output, 4, bannerSize(banner));
                writeBanner(output, banner);
            }
            if (data.hasGachaRandom()) output.writeUInt32(5, data.getGachaRandom());
            if (data.hasRetcode()) output.writeUInt32(10, data.getRetcode());
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native gacha banner list", e);
        }
        output.checkNoSpaceLeft();
        return bytes;
    }

    public static byte[] encode(DoGachaScRsp data) {
        int size = 0;
        for (GachaItem item : data.getGachaItemList()) size = Math.addExact(size, messageSize(4, item.getSerializedSize()));
        if (data.hasGachaId()) size = Math.addExact(size, ProtoSink.computeUInt32Size(9, data.getGachaId()));
        if (data.hasGachaNum()) size = Math.addExact(size, ProtoSink.computeUInt32Size(13, data.getGachaNum()));
        if (data.hasRetcode()) size = Math.addExact(size, ProtoSink.computeUInt32Size(14, data.getRetcode()));
        byte[] bytes = new byte[size];
        ProtoSink output = ProtoSink.newInstance(bytes, 0, size);
        try {
            for (GachaItem item : data.getGachaItemList()) writeMessage(output, 4, item);
            if (data.hasGachaId()) output.writeUInt32(9, data.getGachaId());
            if (data.hasGachaNum()) output.writeUInt32(13, data.getGachaNum());
            if (data.hasRetcode()) output.writeUInt32(14, data.getRetcode());
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native gacha draw", e);
        }
        // The old response ceiling_num has no proven current field. Keep its DTO and player state;
        // GetGachaCeiling and each standard-banner ceiling still expose that existing count.
        output.checkNoSpaceLeft();
        return bytes;
    }

    private static int bannerSize(GachaInfo banner) {
        if (banner.getPIAIMLOHFGF().length() != 0) {
            throw new UnsupportedOperationException("4.7.52 legacy gacha PIAIMLOHFGF has no verified native field");
        }
        int size = 0;
        if (banner.hasEndTime()) size = Math.addExact(size, ProtoSink.computeInt64Size(1, banner.getEndTime()));
        size = Math.addExact(size, packedSize(2, banner.getUpInfo()));
        size = Math.addExact(size, packedSize(3, banner.getFeatured()));
        if (banner.hasHistoryUrl()) size = Math.addExact(size, ProtoSink.computeStringSize(4, banner.getHistoryUrl()));
        if (banner.hasGachaCeiling()) size = Math.addExact(size, messageSize(5, banner.getGachaCeiling().getSerializedSize()));
        if (banner.hasBeginTime()) size = Math.addExact(size, ProtoSink.computeInt64Size(7, banner.getBeginTime()));
        if (banner.hasDetailUrl()) size = Math.addExact(size, ProtoSink.computeStringSize(11, banner.getDetailUrl()));
        if (banner.hasGachaId()) size = Math.addExact(size, ProtoSink.computeUInt32Size(14, banner.getGachaId()));
        return size;
    }

    private static void writeBanner(ProtoSink output, GachaInfo banner) throws IOException {
        if (banner.hasEndTime()) output.writeInt64(1, banner.getEndTime());
        // Pinned M7H BannerConfig.ToInfo uses prize_item_list for the display pool and field#3 for featured five-stars.
        writePacked(output, 2, banner.getUpInfo());
        writePacked(output, 3, banner.getFeatured());
        if (banner.hasHistoryUrl()) output.writeString(4, banner.getHistoryUrl());
        if (banner.hasGachaCeiling()) writeMessage(output, 5, banner.getGachaCeiling());
        if (banner.hasBeginTime()) output.writeInt64(7, banner.getBeginTime());
        if (banner.hasDetailUrl()) output.writeString(11, banner.getDetailUrl());
        if (banner.hasGachaId()) output.writeUInt32(14, banner.getGachaId());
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
