package emu.lunarcore.server.packet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import us.hebi.quickbuf.ProtoSink;

/** Native empty lobby state for modules without a modeled persistent run.
 *
 * The beta client dereferences these singular containers during login. Empty
 * progress lists leave content locked; no areas, talents, archives, inventory
 * or rewards are created here. Optional run state stays absent.
 */
public final class NativeRogueLobby4752 {
    private static final byte[] EMPTY = new byte[0];
    private static final byte[] CHESS_QUERY = message(out -> child(out, 2, message(query -> {
        // 4.8.51 ChessRogueQueryScRsp: 2=PPAGCEGGCAK { 2=LPCINMGGCNI, 7=MOOKMKEKMKC, 9=FJKGDHKKDFF, 12=DDAFEPBGOHK(8=FDBDLBAPDBE) }
        child(query, 2, EMPTY);
        child(query, 7, EMPTY);
        child(query, 9, EMPTY);
        child(query, 12, message(tree -> child(tree, 8, EMPTY)));
    })));
    private static final byte[] TOURN_QUERY = message(out -> child(out, 10, message(query -> {
        // 4.8.51 RogueTournQueryScRsp: 10=KIKEAJJLAMH { 1=MDLPIFCHFPJ(3=FDBDLBAPDBE), 3=JGJEICAELEB, 6=HMGGOEHMIJO,
        // 11=HMOECPBNAOK, 12=KGPIEEKIEME(13=FDBDLBAPDBE), 13=JGMDJIENFFH, 14=CJOCDGGCPCN }
        child(query, 1, message(talents -> child(talents, 3, EMPTY)));
        child(query, 3, EMPTY);
        child(query, 6, EMPTY);
        child(query, 11, EMPTY);
        child(query, 12, message(talents -> child(talents, 13, EMPTY)));
        child(query, 13, EMPTY);
        child(query, 14, EMPTY);
    })));

    private NativeRogueLobby4752() { }

    public static byte[] chessQuery() {
        return CHESS_QUERY.clone();
    }

    public static byte[] tournQuery() {
        return TOURN_QUERY.clone();
    }

    @FunctionalInterface private interface Body { void write(ProtoSink out) throws IOException; }

    private static byte[] message(Body body) {
        var bytes = new ByteArrayOutputStream();
        try {
            body.write(ProtoSink.newInstance(bytes));
        } catch (IOException failure) {
            throw new IllegalStateException("Could not encode native rogue lobby state", failure);
        }
        return bytes.toByteArray();
    }

    private static void child(ProtoSink out, int field, byte[] body) throws IOException {
        out.writeUInt32NoTag((field << 3) | 2);
        out.writeUInt32NoTag(body.length);
        out.writeRawBytes(body);
    }
}
