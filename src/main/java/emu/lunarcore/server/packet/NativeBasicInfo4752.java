package emu.lunarcore.server.packet;

import java.io.IOException;

import us.hebi.quickbuf.ProtoSink;

/**
 * Native 4.7.52 wire boundary for LunarCore's existing basic player information.
 *
 * The scalar routes are verified against the current descriptor. The settings
 * message uses the pinned M7H presence policy: singular native child messages
 * are present and empty. Obsolete settings leaves are not semantically aliased,
 * and this encoder does not introduce privacy settings or player state changes.
 */
public final class NativeBasicInfo4752 {
    private static final int CUR_DAY = 1;
    private static final int GAMEPLAY_BIRTHDAY = 2;
    private static final int NEXT_RECOVER_TIME = 6;
    private static final int GENDER = 8;
    private static final int WEEK_COCOON_FINISHED_COUNT = 10;
    private static final int PLAYER_SETTING_INFO = 14;
    private static final int IS_GENDER_SET = 15;

    private static final int EMPTY_SETTINGS_CHILD_13 = 13;
    private static final int EMPTY_SETTINGS_CHILD_1144 = 1144;
    private static final int EMPTY_SETTINGS_CHILD_1405 = 1405;
    private static final byte[] EMPTY_SETTINGS = createEmptySettings();

    private NativeBasicInfo4752() {
    }

    /** Java int/long values retain the exact uint32/int64 wire bits. */
    public static byte[] encode(int curDay, boolean isGenderSet, int gender,
            int weekCocoonFinishedCount, long nextRecoverTime, int gameplayBirthday) {
        int size = ProtoSink.computeUInt32Size(CUR_DAY, curDay);
        size = Math.addExact(size, ProtoSink.computeUInt32Size(GAMEPLAY_BIRTHDAY, gameplayBirthday));
        size = Math.addExact(size, ProtoSink.computeInt64Size(NEXT_RECOVER_TIME, nextRecoverTime));
        size = Math.addExact(size, ProtoSink.computeUInt32Size(GENDER, gender));
        size = Math.addExact(size, ProtoSink.computeUInt32Size(WEEK_COCOON_FINISHED_COUNT, weekCocoonFinishedCount));
        size = Math.addExact(size, messageSize(PLAYER_SETTING_INFO, EMPTY_SETTINGS.length));
        size = Math.addExact(size, ProtoSink.computeBoolSize(IS_GENDER_SET, isGenderSet));

        byte[] bytes = new byte[size];
        ProtoSink output = ProtoSink.newInstance(bytes, 0, bytes.length);
        try {
            output.writeUInt32(CUR_DAY, curDay);
            output.writeUInt32(GAMEPLAY_BIRTHDAY, gameplayBirthday);
            output.writeInt64(NEXT_RECOVER_TIME, nextRecoverTime);
            output.writeUInt32(GENDER, gender);
            output.writeUInt32(WEEK_COCOON_FINISHED_COUNT, weekCocoonFinishedCount);
            writeMessageHeader(output, PLAYER_SETTING_INFO, EMPTY_SETTINGS.length);
            output.writeRawBytes(EMPTY_SETTINGS);
            output.writeBool(IS_GENDER_SET, isGenderSet);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native basic player information", e);
        }
        output.checkNoSpaceLeft();
        return bytes;
    }

    private static byte[] createEmptySettings() {
        int size = messageSize(EMPTY_SETTINGS_CHILD_13, 0);
        size = Math.addExact(size, messageSize(EMPTY_SETTINGS_CHILD_1144, 0));
        size = Math.addExact(size, messageSize(EMPTY_SETTINGS_CHILD_1405, 0));
        byte[] bytes = new byte[size];
        ProtoSink output = ProtoSink.newInstance(bytes, 0, bytes.length);
        try {
            writeMessageHeader(output, EMPTY_SETTINGS_CHILD_13, 0);
            writeMessageHeader(output, EMPTY_SETTINGS_CHILD_1144, 0);
            writeMessageHeader(output, EMPTY_SETTINGS_CHILD_1405, 0);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native empty player settings", e);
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
