package emu.lunarcore.server.game;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import io.netty.buffer.ByteBuf;

/** Bounded big-endian game frames. No payload allocation happens during decoding. */
public final class GameFrameCodec {
    public static final int HEADER_MAGIC = 0x9d74c714;
    public static final int TAIL_MAGIC = 0xd7a152c8;
    public static final int HEADER_SIZE = 12;
    public static final int TAIL_SIZE = 4;
    public static final int FIXED_SIZE = HEADER_SIZE + TAIL_SIZE;
    private static final byte[] EMPTY = new byte[0];

    private GameFrameCodec() {
    }

    /**
     * Validate one complete frame before advancing the input reader index.
     * Returned read-only views borrow the input until the synchronous handler
     * returns; callers retaining a view must manage its reference count.
     */
    public static Frame read(ByteBuf input) {
        int begin = input.readerIndex();
        int remaining = input.readableBytes();
        if (remaining < FIXED_SIZE) throw new FrameException(Reason.TRUNCATED_FRAME, begin, remaining);
        if ((int) uint32(input, begin) != HEADER_MAGIC) {
            throw new FrameException(Reason.HEADER_MAGIC, begin, remaining);
        }
        int command = uint16(input, begin + 4);
        int headerLength = uint16(input, begin + 6);
        long bodyLength = uint32(input, begin + 8);
        long frameLength = FIXED_SIZE + (long) headerLength + bodyLength;
        // In particular uint32 values with the high bit set cannot become a
        // negative Java array length or trigger an allocation before this check.
        if (frameLength > remaining) throw new FrameException(Reason.DECLARED_LENGTH, begin, remaining);
        int bodyBegin = begin + HEADER_SIZE + headerLength;
        int bodySize = (int) bodyLength; // bounded by the actual ByteBuf remaining above
        if ((int) uint32(input, bodyBegin + bodySize) != TAIL_MAGIC) {
            throw new FrameException(Reason.TAIL_MAGIC, begin, remaining);
        }
        ByteBuf header = input.slice(begin + HEADER_SIZE, headerLength).asReadOnly();
        ByteBuf body = input.slice(bodyBegin, bodySize).asReadOnly();
        input.skipBytes((int) frameLength);
        return new Frame(command, header, body);
    }

    /** Allocate a frame with a zero-filled body for direct ProtoSink serialization. */
    public static byte[] allocate(int command, byte[] header, int bodyLength) {
        byte[] head = header == null ? EMPTY : header;
        if (command < 0 || command > 0xffff) throw new IllegalArgumentException("Command must fit uint16");
        if (head.length > 0xffff) throw new IllegalArgumentException("Packet header must fit uint16");
        if (bodyLength < 0) throw new IllegalArgumentException("Negative game body length");
        long size = FIXED_SIZE + (long) head.length + bodyLength;
        if (size > Integer.MAX_VALUE) throw new IllegalArgumentException("Game frame exceeds Java array range");
        byte[] bytes = new byte[(int) size];
        ByteBuffer output = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN);
        output.putInt(HEADER_MAGIC).putShort((short) command).putShort((short) head.length)
                .putInt(bodyLength).put(head);
        output.putInt(bytes.length - TAIL_SIZE, TAIL_MAGIC);
        return bytes;
    }

    public static byte[] encode(int command, byte[] header, byte[] body) {
        byte[] payload = body == null ? EMPTY : body;
        byte[] bytes = allocate(command, header, payload.length);
        int headerLength = header == null ? 0 : header.length;
        System.arraycopy(payload, 0, bytes, HEADER_SIZE + headerLength, payload.length);
        return bytes;
    }

    /** Replace one cached frame's head without mutating its bytes or reader index. */
    public static byte[] replaceHeader(ByteBuf cached, byte[] header) {
        ByteBuf view = cached.duplicate();
        Frame frame = read(view);
        if (view.isReadable()) {
            throw new FrameException(Reason.TRAILING_CACHED_FRAME, view.readerIndex(), view.readableBytes());
        }
        byte[] bytes = allocate(frame.command(), header, frame.body().readableBytes());
        frame.body().getBytes(frame.body().readerIndex(), bytes,
                HEADER_SIZE + (header == null ? 0 : header.length), frame.body().readableBytes());
        return bytes;
    }

    // Absolute byte reads intentionally ignore the ByteBuf's configured order.
    private static int uint16(ByteBuf input, int offset) {
        return (input.getUnsignedByte(offset) << 8) | input.getUnsignedByte(offset + 1);
    }

    private static long uint32(ByteBuf input, int offset) {
        return ((long) input.getUnsignedByte(offset) << 24)
                | ((long) input.getUnsignedByte(offset + 1) << 16)
                | ((long) input.getUnsignedByte(offset + 2) << 8)
                | input.getUnsignedByte(offset + 3);
    }

    public record Frame(int command, ByteBuf header, ByteBuf body) {
    }

    public enum Reason {
        TRUNCATED_FRAME, HEADER_MAGIC, DECLARED_LENGTH, TAIL_MAGIC, TRAILING_CACHED_FRAME
    }

    /** Metadata-only error; no header, payload, token or key is included. */
    public static final class FrameException extends IllegalArgumentException {
        private final Reason reason;
        private final int offset;
        private final int remaining;

        private FrameException(Reason reason, int offset, int remaining) {
            super(reason.name());
            this.reason = reason;
            this.offset = offset;
            this.remaining = remaining;
        }

        public Reason reason() { return reason; }
        public int offset() { return offset; }
        public int remaining() { return remaining; }
    }
}
