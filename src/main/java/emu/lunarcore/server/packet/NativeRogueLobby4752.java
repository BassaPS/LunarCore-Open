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
    private static final byte[] CHESS_QUERY = message(out -> child(out, 12, message(query -> {
        child(query, 2, EMPTY); // Nous dice collection, without branches/selections.
        child(query, 3, EMPTY); // Additional query state, without discovered entries.
        child(query, 9, EMPTY); // Unlocked-difficulty progress collection.
        child(query, 10, message(tree -> child(tree, 3, EMPTY))); // Talent tree, no enabled rows.
    })));
    private static final byte[] TOURN_QUERY = message(out -> child(out, 10, message(query -> {
        child(query, 4, EMPTY); // Required query state; retain default scalar values.
        child(query, 5, message(talents -> child(talents, 1, EMPTY)));
        child(query, 6, EMPTY); // Discovered handbook entries.
        child(query, 8, EMPTY); // No active season announced by this implementation.
        child(query, 10, EMPTY); // Weekly challenge progress.
        child(query, 13, message(talents -> child(talents, 6, EMPTY)));
        child(query, 15, EMPTY); // Season experience/reward progress.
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
