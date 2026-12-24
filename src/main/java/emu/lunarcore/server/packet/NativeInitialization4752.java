package emu.lunarcore.server.packet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import emu.lunarcore.data.GameData;
import emu.lunarcore.proto.GetFriendLoginInfoScRspOuterClass.GetFriendLoginInfoScRsp;
import emu.lunarcore.proto.GetJukeboxDataScRspOuterClass.GetJukeboxDataScRsp;
import emu.lunarcore.proto.GetOfferingInfoScRspOuterClass.GetOfferingInfoScRsp;
import emu.lunarcore.proto.GetPamSkinDataScRspOuterClass.GetPamSkinDataScRsp;
import emu.lunarcore.proto.GetPetDataScRspOuterClass.GetPetDataScRsp;
import emu.lunarcore.proto.UpdateFeatureSwitchScNotifyOuterClass.UpdateFeatureSwitchScNotify;
import emu.lunarcore.proto.QueryProductInfoScRspOuterClass.QueryProductInfoScRsp;
import emu.lunarcore.proto.BattlePassInfoNotifyOuterClass.BattlePassInfoNotify;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.RepeatedInt;

/** Finite initialization boundaries for beta 4.7.52. Generated legacy DTO APIs stay intact. */
public final class NativeInitialization4752 {
    private NativeInitialization4752() { }

    public static byte[] encode(GetJukeboxDataScRsp data) {
        return message(out -> {
            // M7H's now-playing -> current-track wrapper is required even for no selected track.
            child(out, 2, message(now -> child(now, 1, message(track -> {
                if (data.hasPlayingId()) track.writeUInt32(1, data.getPlayingId());
            }))));
            for (var music : data.getMusicList()) child(out, 8, message(item -> {
                if (music.hasUnkbool()) item.writeBool(4, music.getUnkbool());
                if (music.hasGroupId()) item.writeUInt32(6, music.getGroupId());
                if (music.hasId()) item.writeUInt32(14, music.getId());
            }));
            if (data.hasRetcode()) out.writeUInt32(13, data.getRetcode());
        });
    }

    public static byte[] encode(GetPamSkinDataScRsp data) {
        return message(out -> {
            int current = data.getCurrentPamSkinId();
            // The retained player default was 25200; native Pam_00 is 252000.
            // Normalize only this proven legacy alias at the wire boundary, never in the database.
            if (current == 25200 && !GameData.getPomSkinExcelMap().containsKey(current)
                    && GameData.getPomSkinExcelMap().containsKey(252000)) current = 252000;
            if (data.hasCurrentPamSkinId() && current != 0 && !GameData.getPomSkinExcelMap().containsKey(current)) {
                out.writeUInt32(5, Retcode.FEATURE_SWITCH_CLOSED.getVal());
                if (GameData.getPomSkinExcelMap().containsKey(252000)) out.writeUInt32(4, 252000);
            } else {
                if (data.hasCurrentPamSkinId()) out.writeUInt32(4, current);
                if (data.hasRetcode()) out.writeUInt32(5, data.getRetcode());
            }
            packed(out, 14, data.getUnlockedPamSkins());
        });
    }

    public static byte[] encode(GetFriendLoginInfoScRsp data) {
        return message(out -> {
            if (data.hasRetcode()) out.writeUInt32(15, data.getRetcode());
            packed(out, 4, data.getFriendUidList());
        });
    }

    public static byte[] encode(GetOfferingInfoScRsp data) {
        for (var offering : data.getOfferingInfoList()) {
            if (offering.hasTotalSubmittedNum() || offering.hasSubmittedNum() || offering.getTakenRewardLevelList().length() != 0)
                throw new UnsupportedOperationException("Legacy offering XP/reward fields have no verified semantic mapping");
        }
        return message(out -> {
            if (data.hasRetcode()) out.writeUInt32(2, data.getRetcode());
            for (var offering : data.getOfferingInfoList()) child(out, 6, message(item -> {
                if (offering.hasOfferingId()) item.writeUInt32(5, offering.getOfferingId());
                if (offering.hasOfferingLevel()) item.writeUInt32(6, offering.getOfferingLevel());
                if (offering.hasOfferingState()) item.writeEnum(13, offering.getOfferingStateValue());
            }));
        });
    }

    public static byte[] encode(GetPetDataScRsp data) {
        return message(out -> {
            // Positive legacy selections require an unverified native reference enum. Report unavailable,
            // preserve the stored selection, and still complete initialization with valid containers.
            if (data.getCurPetId() != 0) out.writeUInt32(5, Retcode.FEATURE_SWITCH_CLOSED.getVal());
            else if (data.hasRetcode()) out.writeUInt32(5, data.getRetcode());
            // Native clients initialize both lineup and current-pet containers, including the empty case.
            child(out, 4, new byte[0]);
            child(out, 12, new byte[0]);
            packed(out, 15, data.getPetIdList());
        });
    }

    public static byte[] encode(UpdateFeatureSwitchScNotify data) {
        return message(out -> {
            // Descendant tags/types are recursively byte-identical; preserve opaque values verbatim.
            // 4.8.51 top-level switch_info_list is field 12.
            for (var info : data.getSwitchInfoList()) out.writeMessage(12, info);
        });
    }

    public static byte[] encode(QueryProductInfoScRsp data) {
        if (data.getProductList().length() != 0)
            throw new UnsupportedOperationException("Legacy product entries lack a verified complete native semantic mapping");
        // The two old fixed gift-coin version markers have no proven native aliases. Retire those
        // wire fields instead of guessing opaque fields 6/13; no purchasing state is changed here.
        return message(out -> {
            if (data.hasMonthCardOutdateTime()) out.writeUInt64(12, data.getMonthCardOutdateTime());
            if (data.hasRetcode()) out.writeUInt32(14, data.getRetcode());
        });
    }

    public static byte[] encode(BattlePassInfoNotify data) {
        // 4.8.51 BattlePassInfoNotify: level=10, exp=7.
        return message(out -> {
            if (data.hasLevel()) out.writeUInt32(10, data.getLevel());
            if (data.hasExp()) out.writeUInt32(7, data.getExp());
        });
    }

    @FunctionalInterface private interface Body { void write(ProtoSink out) throws IOException; }
    private static byte[] message(Body body) {
        var bytes = new ByteArrayOutputStream();
        try { body.write(ProtoSink.newInstance(bytes)); }
        catch (IOException failure) { throw new IllegalStateException("Could not encode native initialization response", failure); }
        return bytes.toByteArray();
    }
    private static void child(ProtoSink out, int field, byte[] body) throws IOException {
        out.writeUInt32NoTag((field << 3) | 2); out.writeUInt32NoTag(body.length); out.writeRawBytes(body);
    }
    private static void packed(ProtoSink out, int field, RepeatedInt values) throws IOException {
        if (values.length() == 0) return;
        out.writeUInt32NoTag((field << 3) | 2); out.writePackedUInt32NoTag(values);
    }
}
