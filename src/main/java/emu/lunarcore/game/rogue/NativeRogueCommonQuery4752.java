package emu.lunarcore.game.rogue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/** Primary 4.8.51 CommonRogueQueryCsReq (5=query_list) / CommonRogueQueryScRsp (9=CCKJAEDDDCL { 4=CDDEIPOBBCN { 4=BHAGLNBNGBP } }). */
public final class NativeRogueCommonQuery4752 {
    private NativeRogueCommonQuery4752() {}
    public static byte[] response(byte[] request) throws IOException {
        List<Integer> types = new ArrayList<>(); var input = ProtoSource.newInstance(request);
        while (true) {
            int tag = input.readTag(); if (tag == 0) break;
            if (tag == 40) types.add(input.readUInt32());
            else if (tag == 42) {
                int oldLimit = input.pushLimit(input.readUInt32());
                while (!input.isAtEnd()) { types.add(input.readUInt32()); if (types.size() > 32) throw new IOException("Too many Rogue query types"); }
                input.popLimit(oldLimit);
            } else if (!input.skipField(tag)) break;
            if (types.size() > 32) throw new IOException("Too many Rogue query types");
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(); ProtoSink output = ProtoSink.newInstance(bytes);
        for (int type : types) {
            // 4.8.51 CCKJAEDDDCL field 4 (tag 34) -> CDDEIPOBBCN field 4 (tag 34, packed [0..5]).
            byte[] entry = type == 15 ? new byte[] {34, 8, 34, 6, 0, 1, 2, 3, 4, 5} : new byte[0];
            output.writeUInt32NoTag(74); output.writeUInt32NoTag(entry.length); output.writeRawBytes(entry);
        }
        return bytes.toByteArray();
    }
}
