package emu.lunarcore.server.packet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import emu.lunarcore.proto.GetLineupAvatarDataScRspOuterClass.GetLineupAvatarDataScRsp;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/** Finite native boundary. Existing LineupInfo and sync wrappers already use native tags. */
public final class NativeLineup4752 {
    private NativeLineup4752() { }
    public record Slot(int slot, int id, int avatarType, int assistUid) { }
    public record Replacement(int index, int extraType, int leaderSlot, boolean virtual, List<Slot> slots) { }

    public static Replacement parseReplacement(byte[] bytes) throws IOException {
        var input = ProtoSource.newInstance(bytes);
        int index = 0, extra = 0, leader = 0;
        boolean virtual = false;
        List<Slot> slots = new ArrayList<>(4);
        // 4.8.51 ReplaceLineupCsReq (711): extra=1, leader=6, index=9, virtual=12, slots=15
        for (int tag; (tag = input.readTag()) != 0;) {
            switch (tag) {
                case (1 << 3) -> extra = input.readEnum();
                case (6 << 3) -> leader = input.readUInt32();
                case (9 << 3) -> index = input.readUInt32();
                case (12 << 3) -> virtual = input.readBool();
                case ((15 << 3) | 2) -> {
                    if (slots.size() == 4) throw new IOException("Lineup contains more than four slots");
                    int length = input.readLength();
                    if (length > 65536) throw new IOException("Lineup slot exceeds size limit");
                    int oldLimit = input.pushLimit(length);
                    try {
                        int slot = 0, id = 0, type = 0, assist = 0;
                        // 4.8.51 DBMILNKFCJP: avatar_type=1, id=4, slot=9, assist_uid=12
                        for (int child; (child = input.readTag()) != 0;) {
                            switch (child) {
                                case (1 << 3) -> type = input.readEnum();
                                case (4 << 3) -> id = input.readUInt32();
                                case (9 << 3) -> slot = input.readUInt32();
                                case (12 << 3) -> assist = input.readUInt32();
                                default -> skip(input, child);
                            }
                        }
                        slots.add(new Slot(slot, id, type, assist));
                    } finally { input.popLimit(oldLimit); }
                }
                default -> skip(input, tag);
            }
        }
        return new Replacement(index, extra, leader, virtual, List.copyOf(slots));
    }

    public static byte[] result(int retcodeField, boolean success) {
        return message(out -> out.writeUInt32(retcodeField, success ? 0 : 1));
    }

    public static byte[] encode(GetLineupAvatarDataScRsp data) {
        // 4.8.51 GetLineupAvatarDataScRsp (735): retcode=7, avatar_list=10 (PDJFHJFADOI: avatar_type=4, hp=7, id=14)
        return message(out -> {
            if (data.hasRetcode()) out.writeUInt32(7, data.getRetcode());
            for (var avatar : data.getLineupAvatarDataList()) {
                byte[] bytes = message(child -> {
                    if (avatar.hasAvatarType()) child.writeEnum(4, avatar.getAvatarTypeValue());
                    if (avatar.hasHp()) child.writeUInt32(7, avatar.getHp());
                    if (avatar.hasId()) child.writeUInt32(14, avatar.getId());
                });
                out.writeUInt32NoTag((10 << 3) | 2);
                out.writeUInt32NoTag(bytes.length);
                out.writeRawBytes(bytes);
            }
        });
    }

    @FunctionalInterface private interface Body { void write(ProtoSink out) throws IOException; }
    private static byte[] message(Body body) {
        var bytes = new ByteArrayOutputStream();
        try { body.write(ProtoSink.newInstance(bytes)); }
        catch (IOException failure) { throw new IllegalStateException("Could not encode native lineup response", failure); }
        return bytes.toByteArray();
    }
    private static void skip(ProtoSource input, int tag) throws IOException {
        if (!input.skipField(tag)) throw new IOException("Unexpected lineup end group");
    }
}
