package emu.lunarcore.server.game.crypto;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Standard MT19937-64 for client packet keys, never for account/token randomness. */
public final class Mt19937_64 {
    public static final int PACKET_KEY_SIZE = 4096;
    private final long[] state = new long[312];
    private int index = state.length;

    public Mt19937_64(long seed) {
        state[0] = seed;
        for (int i = 1; i < state.length; i++) {
            long previous = state[i - 1];
            state[i] = 6364136223846793005L * (previous ^ (previous >>> 62)) + i;
        }
    }

    public long nextLong() {
        if (index == state.length) {
            for (int i = 0; i < state.length; i++) {
                long joined = (state[i] & 0xffffffff80000000L) | (state[(i + 1) % state.length] & 0x7fffffffL);
                state[i] = state[(i + 156) % state.length] ^ (joined >>> 1)
                        ^ ((joined & 1) == 0 ? 0 : 0xb5026f5aa96619e9L);
            }
            index = 0;
        }
        long value = state[index++];
        value ^= (value >>> 29) & 0x5555555555555555L;
        value ^= (value << 17) & 0x71d67fffeda60000L;
        value ^= (value << 37) & 0xfff7eee000000000L;
        return value ^ (value >>> 43);
    }

    public static byte[] sessionKey(long seed) {
        return packetKey(seed, ByteOrder.BIG_ENDIAN);
    }

    static byte[] dispatchKey(long seed) {
        return packetKey(seed, ByteOrder.LITTLE_ENDIAN);
    }

    private static byte[] packetKey(long seed, ByteOrder order) {
        ByteBuffer output = ByteBuffer.allocate(PACKET_KEY_SIZE).order(order);
        Mt19937_64 generator = new Mt19937_64(seed);
        while (output.hasRemaining()) output.putLong(generator.nextLong());
        return output.array();
    }

    /** XOR position restarts at zero for each complete KCP message, including all its frames. */
    public static void xorMessage(byte[] message, byte[] key) {
        if (key == null || key.length != PACKET_KEY_SIZE) {
            throw new IllegalArgumentException("Packet XOR key must contain 4096 bytes");
        }
        for (int i = 0; i < message.length; i++) message[i] ^= key[i & (PACKET_KEY_SIZE - 1)];
    }
}
