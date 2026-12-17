package emu.lunarcore.game.rogue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import emu.lunarcore.proto.ItemOuterClass.Item;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/** Primary1890/1886, verified against native KHKGDGBHHPK/CBOLGFEIIOA. */
public final class NativeRogueImmersion4752 {
    private NativeRogueImmersion4752() {}
    public record Request(int entityId, boolean useStamina) {}
    public static Request request(byte[] body) throws IOException {
        if (body.length > 4096) throw new IOException("Immersion request too large");
        var in = ProtoSource.newInstance(body); int entity = 0; boolean stamina = false, entitySeen = false, paymentSeen = false;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == 16) { if (entitySeen) throw new IOException("Duplicate immersion entity"); entitySeen = true; entity = in.readUInt32(); }
            else if (tag == 80) { if (paymentSeen) throw new IOException("Duplicate immersion payment"); paymentSeen = true; int value = in.readUInt32(); if (value != 0 && value != 1) throw new IOException("Invalid immersion bool"); stamina = value == 1; }
            else if (!in.skipField(tag)) throw new IOException("Unexpected immersion end group");
        }
        return new Request(entity, stamina);
    }
    public static byte[] result(int code, RogueProgress.ImmersionClaim claim) {
        return message(out -> {
            if (code != 0) { out.writeUInt32(2, code); return; }
            // Client always consumes both lists and the auto-decompose child, even when empty.
            child(out, 5, new byte[0]); child(out, 15, new byte[0]);
            child(out, 9, message(items -> {
                for (var relic : claim.relics) child(items, 10, Item.newInstance().setItemId(relic.itemId).setNum(1)
                        .setUniqueId(relic.responseUid).setMainAffixId(relic.mainAffix).toByteArray());
                if (claim.trailblazeExp > 0) child(items, 10, Item.newInstance().setItemId(22).setNum(claim.trailblazeExp).toByteArray());
                if (claim.credits > 0) child(items, 10, Item.newInstance().setItemId(2).setNum(claim.credits).toByteArray());
            }));
        });
    }
    public static int exchangeRequest(byte[] body) throws IOException {
        if (body.length > 4096) throw new IOException("Immersion exchange too large");
        var in = ProtoSource.newInstance(body); int count = 0; boolean seen = false;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == 32) { if (seen) throw new IOException("Duplicate immersion exchange count"); seen = true; count = in.readUInt32(); }
            else if (!in.skipField(tag)) throw new IOException("Unexpected immersion exchange end group");
        }
        return count;
    }
    public static byte[] exchangeResult(int code, int count) { return message(out -> { if (code != 0) out.writeUInt32(6, code); else out.writeUInt32(2, count); }); }
    private interface Writer { void write(ProtoSink out) throws IOException; }
    private static byte[] message(Writer writer) { try { var bytes = new ByteArrayOutputStream(); writer.write(ProtoSink.newInstance(bytes)); return bytes.toByteArray(); } catch (IOException error) { throw new IllegalStateException(error); } }
    private static void child(ProtoSink out, int tag, byte[] body) throws IOException { out.writeUInt32NoTag((tag << 3) | 2); out.writeUInt32NoTag(body.length); out.writeRawBytes(body); }
}
