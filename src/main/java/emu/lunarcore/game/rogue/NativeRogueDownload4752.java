package emu.lunarcore.game.rogue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/** Primary EKFCDGNOAIN1804 / BHLEHMNFHPJ1888. Owned request14 maps to response12; request9/response14 are the separate trial channel. */
public final class NativeRogueDownload4752 {
    private NativeRogueDownload4752() {}
    public record Request(int propEntityId, List<Integer> owned, List<Integer> trial) {}
    public static Request request(byte[] body) throws IOException {
        if (body.length > 4096) throw new IOException("Rogue download request too large");
        var in = ProtoSource.newInstance(body); var owned = new ArrayList<Integer>(); var trial = new ArrayList<Integer>();
        int prop = 0; boolean seenProp = false;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == 80) { if (seenProp) throw new IOException("Duplicate download prop"); seenProp = true; prop = in.readUInt32(); }
            else if (tag == 72 || tag == 112) { var ids = tag == 112 ? owned : trial; ids.add(in.readUInt32()); if (ids.size() > 4) throw new IOException("Too many download IDs"); }
            else if (tag == 74 || tag == 114) {
                var ids = tag == 114 ? owned : trial; int limit = in.pushLimit(in.readUInt32());
                while (!in.isAtEnd()) { ids.add(in.readUInt32()); if (ids.size() > 4) throw new IOException("Too many download IDs"); } in.popLimit(limit);
            } else if (!in.skipField(tag)) throw new IOException("Unexpected download group");
        }
        return new Request(prop, List.copyOf(owned), List.copyOf(trial));
    }
    public static byte[] response(int retcode, List<Integer> owned) {
        try {
            var bytes = new ByteArrayOutputStream(); var out = ProtoSink.newInstance(bytes);
            if (retcode != 0) out.writeUInt32(1, retcode);
            else for (int id : owned) out.writeUInt32(12, id);
            return bytes.toByteArray();
        } catch (IOException impossible) { throw new IllegalStateException(impossible); }
    }
}
