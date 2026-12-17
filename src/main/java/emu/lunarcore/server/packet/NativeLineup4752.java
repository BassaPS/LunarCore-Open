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
        for (int tag; (tag = input.readTag()) != 0;) {
            switch (tag) {
                case 24 -> leader = input.readUInt32();
                case 72 -> index = input.readUInt32();
                case 80 -> extra = input.readEnum();
                case 104 -> virtual = input.readBool();
                case 58 -> {
                    if (slots.size() == 4) throw new IOException("Lineup contains more than four slots");
                    int length = input.readLength();
                    if (length > 65536) throw new IOException("Lineup slot exceeds size limit");
                    int oldLimit = input.pushLimit(length);
                    try {
                        int slot = 0, id = 0, type = 0, assist = 0;
                        for (int child; (child = input.readTag()) != 0;) {
                            switch (child) {
                                case 8 -> assist = input.readUInt32();
                                case 80 -> type = input.readEnum();
                                case 104 -> slot = input.readUInt32();
                                case 120 -> id = input.readUInt32();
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
        return message(out -> {
            if (data.hasRetcode()) out.writeUInt32(9, data.getRetcode());
            for (var avatar : data.getLineupAvatarDataList()) {
                byte[] bytes = message(child -> {
                    if (avatar.hasHp()) child.writeUInt32(6, avatar.getHp());
                    if (avatar.hasId()) child.writeUInt32(12, avatar.getId());
                    if (avatar.hasAvatarType()) child.writeEnum(14, avatar.getAvatarTypeValue());
                });
                out.writeUInt32NoTag(106);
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
