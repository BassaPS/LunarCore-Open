package emu.lunarcore.server.packet;

import java.io.IOException;
import java.util.Objects;

import emu.lunarcore.proto.ItemListOuterClass.ItemList;
import us.hebi.quickbuf.ProtoSink;

/**
 * Native 4.7.52 battle-result wire boundary for the existing settlement flow.
 *
 * The scalar/drop tags have verified protocol routes. The three empty ItemList
 * fields follow the pinned M7H serializer; their old semantic names are unknown.
 * That reference leaves both opaque native strings absent, so the old resource
 * and binary version echoes are deliberately retired only from this response.
 * This encodes existing values and does not calculate or grant any rewards.
 */
public final class NativeBattleResult4752 {
    // 4.8.51 PVEBattleResultScRsp (101)
    private static final int RETCODE = 5;
    private static final int EMPTY_ITEM_LIST_FIELD_4 = 4;
    private static final int STAGE_ID = 3;
    private static final int CHECK_IDENTICAL = 13;
    private static final int END_STATUS = 10;
    private static final int BATTLE_ID = 8;
    private static final int EMPTY_ITEM_LIST_FIELD_14 = 14;
    private static final int DROP_DATA = 2;
    private static final int EMPTY_ITEM_LIST_FIELD_713 = 794;

    private NativeBattleResult4752() {
    }

    /** Keep the existing failure result; it is not a synthetic success. */
    public static byte[] encodeFailure() {
        byte[] bytes = new byte[ProtoSink.computeUInt32Size(RETCODE, 1)];
        ProtoSink output = ProtoSink.newInstance(bytes, 0, bytes.length);
        try {
            output.writeUInt32(RETCODE, 1);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native battle failure", e);
        }
        output.checkNoSpaceLeft();
        return bytes;
    }

    /** Java int values retain all uint32 bits, including ids above 0x7fffffff. */
    public static byte[] encodeSuccess(ItemList dropData, int battleId, int stageId, int endStatus) {
        Objects.requireNonNull(dropData, "dropData");
        int dropSize = dropData.getSerializedSize();
        if (dropSize < 0) {
            throw new IllegalArgumentException("Negative serialized battle drop size");
        }

        int size = messageSize(DROP_DATA, dropSize);
        size = Math.addExact(size, ProtoSink.computeUInt32Size(BATTLE_ID, battleId));
        size = Math.addExact(size, ProtoSink.computeUInt32Size(STAGE_ID, stageId));
        size = Math.addExact(size, ProtoSink.computeEnumSize(END_STATUS, endStatus));
        size = Math.addExact(size, ProtoSink.computeBoolSize(CHECK_IDENTICAL, true));
        size = Math.addExact(size, messageSize(EMPTY_ITEM_LIST_FIELD_4, 0));
        size = Math.addExact(size, messageSize(EMPTY_ITEM_LIST_FIELD_14, 0));
        size = Math.addExact(size, messageSize(EMPTY_ITEM_LIST_FIELD_713, 0));

        byte[] bytes = new byte[size];
        ProtoSink output = ProtoSink.newInstance(bytes, 0, bytes.length);
        try {
            writeMessageHeader(output, EMPTY_ITEM_LIST_FIELD_4, 0);
            output.writeUInt32(STAGE_ID, stageId);
            output.writeBool(CHECK_IDENTICAL, true);
            output.writeEnum(END_STATUS, endStatus);
            output.writeUInt32(BATTLE_ID, battleId);
            writeMessageHeader(output, EMPTY_ITEM_LIST_FIELD_14, 0);
            writeMessageHeader(output, DROP_DATA, dropSize);
            dropData.writeTo(output);
            writeMessageHeader(output, EMPTY_ITEM_LIST_FIELD_713, 0);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native battle result", e);
        }
        output.checkNoSpaceLeft();
        return bytes;
    }

    private static int messageSize(int field, int size) {
        return Math.addExact(ProtoSink.computeTagSize(field),
                Math.addExact(ProtoSink.computeUInt32SizeNoTag(size), size));
    }

    private static void writeMessageHeader(ProtoSink output, int field, int size) throws IOException {
        output.writeUInt32NoTag((field << 3) | 2);
        output.writeUInt32NoTag(size);
    }
}
