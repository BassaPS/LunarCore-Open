package emu.lunarcore.server.game;

import io.netty.buffer.ByteBuf;

/**
 * Native 4.7.52 GOCBELPFLHO field 1 is uint32 (descriptor SHA-256
 * 706226cbfc71d8b871576223972d8447c37d32483a517f0e9d51ca84e397ecf3).
 * Its packet-id correlation meaning is retained from the pinned M7H transport.
 */
public final class PacketHead4752 {
    private static final byte[] EMPTY = new byte[0];

    private PacketHead4752() {
    }

    /** Read the last singular field 1, preserving all uint32 bits in Java int. */
    public static int readPacketId(ByteBuf header) {
        Cursor input = new Cursor(header);
        int packetId = 0;
        while (input.remaining() > 0) {
            long tag = input.varint();
            long number = tag >>> 3;
            int wire = (int) (tag & 7);
            if (tag < 0 || number < 1 || number > 0x1fffffff) {
                throw new HeaderException(Reason.INVALID_FIELD);
            }
            if (number == 1 && wire != 0) throw new HeaderException(Reason.INVALID_PACKET_ID_TYPE);
            switch (wire) {
                case 0 -> {
                    long value = input.varint();
                    if (number == 1) {
                        if (value < 0 || value > 0xffffffffL) throw new HeaderException(Reason.PACKET_ID_OVERFLOW);
                        packetId = (int) value;
                    }
                }
                case 1 -> input.skip(8);
                case 2 -> input.skip(input.varint());
                case 5 -> input.skip(4);
                default -> throw new HeaderException(Reason.UNSUPPORTED_WIRE_TYPE);
            }
        }
        return packetId;
    }

    /** ID zero keeps the legacy empty-head representation. */
    public static byte[] encode(int packetId) {
        if (packetId == 0) return EMPTY;
        long value = Integer.toUnsignedLong(packetId);
        int size = 2;
        for (long remaining = value >>> 7; remaining != 0; remaining >>>= 7) size++;
        byte[] bytes = new byte[size];
        bytes[0] = 0x08;
        int position = 1;
        while (value >= 128) {
            bytes[position++] = (byte) ((value & 127) | 128);
            value >>>= 7;
        }
        bytes[position] = (byte) value;
        return bytes;
    }

    /** Only a response inherits request correlation; notifications never do. */
    public static byte[] responseHeader(String commandName, int packetId) {
        return commandName != null && commandName.endsWith("ScRsp") ? encode(packetId) : EMPTY;
    }

    private static final class Cursor {
        private final ByteBuf bytes;
        private final int end;
        private int position;

        private Cursor(ByteBuf bytes) {
            this.bytes = bytes;
            this.position = bytes.readerIndex();
            this.end = bytes.writerIndex();
        }

        private int remaining() { return end - position; }

        private long varint() {
            long value = 0;
            for (int shift = 0; shift < 64; shift += 7) {
                if (remaining() == 0) throw new HeaderException(Reason.TRUNCATED_VARINT);
                int next = bytes.getUnsignedByte(position++);
                if (shift == 63 && next > 1) throw new HeaderException(Reason.VARINT_OVERFLOW);
                value |= (long) (next & 127) << shift;
                if (next < 128) return value;
            }
            throw new HeaderException(Reason.VARINT_OVERFLOW);
        }

        private void skip(long size) {
            if (size < 0 || size > remaining()) throw new HeaderException(Reason.TRUNCATED_FIELD);
            position += (int) size;
        }
    }

    public enum Reason {
        TRUNCATED_VARINT, VARINT_OVERFLOW, INVALID_FIELD, INVALID_PACKET_ID_TYPE,
        PACKET_ID_OVERFLOW, TRUNCATED_FIELD, UNSUPPORTED_WIRE_TYPE
    }

    /** No input bytes are included in diagnostics. */
    public static final class HeaderException extends IllegalArgumentException {
        private final Reason reason;

        private HeaderException(Reason reason) {
            super(reason.name());
            this.reason = reason;
        }

        public Reason reason() { return reason; }
    }
}
