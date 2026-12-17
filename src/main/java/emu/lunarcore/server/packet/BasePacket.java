package emu.lunarcore.server.packet;

import java.io.IOException;

import emu.lunarcore.server.game.GameFrameCodec;
import emu.lunarcore.util.Utils;
import lombok.Getter;
import us.hebi.quickbuf.ProtoMessage;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

@Getter
public class BasePacket {
    public static final int HEADER_CONST = GameFrameCodec.HEADER_MAGIC;
    public static final int TAIL_CONST = GameFrameCodec.TAIL_MAGIC;

    private int cmdId;
    private ProtoMessage<?> data;

    public BasePacket(int cmdId) {
        this.cmdId = cmdId;
    }
    
    public void setCmdId(int cmdId) {
        this.cmdId = cmdId;
    }
    
    public void setData(byte[] data) {
        this.data = new RawProto(data);
    }

    public void setData(ProtoMessage<?> proto) {
        this.data = proto;
    }

    public byte[] build() {
        return this.build(Utils.EMPTY_BYTE_ARRAY);
    }

    /** Keep the old empty-head API while supporting native request correlation. */
    public byte[] build(byte[] header) {
        int protoSize = this.data == null ? 0 : this.data.getSerializedSize();
        byte[] packet = GameFrameCodec.allocate(this.cmdId, header, protoSize);
        int headerLength = header == null ? 0 : header.length;
        ProtoSink output = ProtoSink.newInstance(packet, GameFrameCodec.HEADER_SIZE + headerLength, protoSize);
        try {
            if (this.data != null) {
                this.data.writeTo(output);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode game packet " + this.cmdId, e);
        }
        return packet;
    }
    
    /**
     * A byte array wrapped in a ProtoMessage object
     */
    @SuppressWarnings("rawtypes")
    private static class RawProto extends ProtoMessage {
        private byte[] data;
        
        public RawProto(byte[] data) {
            this.data = data;
        }
        
        @Override
        public ProtoMessage copyFrom(ProtoMessage other) {
            data = other.toByteArray();
            return this;
        }
        
        @Override
        public ProtoMessage clear() {
            data = Utils.EMPTY_BYTE_ARRAY;
            return this;
        }

        @Override
        protected int computeSerializedSize() {
            return data.length;
        }

        @Override
        public void writeTo(ProtoSink output) throws IOException {
            output.writeRawBytes(data);
        }

        @Override
        public ProtoMessage mergeFrom(ProtoSource input) throws IOException {
            return this; // Skip
        }

        @Override
        public boolean equals(Object obj) {
            return false; // Skip
        }

        @Override
        public ProtoMessage clone() {
            return null; // Skip
        }
        
    }
}
