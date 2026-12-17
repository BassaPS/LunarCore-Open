package emu.lunarcore.server.packet;

import java.io.IOException;

import emu.lunarcore.data.excel.TutorialGuideExcel;
import emu.lunarcore.proto.TutorialGuideOuterClass.TutorialGuide;
import emu.lunarcore.proto.TutorialOuterClass.Tutorial;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.recv.HandlerFinishTutorialCsReq;
import emu.lunarcore.server.packet.recv.HandlerUnlockTutorialGuideCsReq;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/** Current tutorial wire boundary. It does not create or change persisted tutorial state. */
public final class NativeTutorial4752 {
    public record GuideRequest(int groupId, int type) {
    }

    private NativeTutorial4752() {
    }

    /** Live dispatch without mutating the registered-handler map. */
    public static boolean tryHandleMissing(GameSession session, int cmdId, byte[] data) throws Exception {
        if (session.getState() != SessionState.ACTIVE) return false;
        if (cmdId == CmdId.UnlockTutorialGuideCsReq) {
            new HandlerUnlockTutorialGuideCsReq().handle(session, data);
            return true;
        }
        if (cmdId == CmdId.FinishTutorialCsReq) {
            new HandlerFinishTutorialCsReq().handle(session, data);
            return true;
        }
        return false;
    }

    public static int readUnlockTutorial(byte[] bytes) throws IOException {
        return readId(bytes, 12);
    }

    public static int readFinishTutorial(byte[] bytes) throws IOException {
        return readId(bytes, 4);
    }

    private static int readId(byte[] bytes, int field) throws IOException {
        ProtoSource input = ProtoSource.newInstance(bytes);
        int id = 0;
        while (true) {
            int tag = input.readTag();
            if (tag == 0) return id;
            if (tag == (field << 3)) id = input.readUInt32();
            else if (!input.skipField(tag)) return id;
        }
    }

    public static GuideRequest readGuide(byte[] bytes, boolean unlock) throws IOException {
        ProtoSource input = ProtoSource.newInstance(bytes);
        int groupId = 0;
        int type = 0;
        int groupTag = (unlock ? 2 : 7) << 3;
        int typeTag = (unlock ? 1 : 4) << 3;
        while (true) {
            int tag = input.readTag();
            if (tag == 0) return new GuideRequest(groupId, type);
            if (tag == groupTag) groupId = input.readUInt32();
            else if (tag == typeTag) type = input.readEnum();
            else if (!input.skipField(tag)) return new GuideRequest(groupId, type);
        }
    }

    public static byte[] unlockTutorial(int id) {
        return tutorialResponse(id, 1);
    }

    public static byte[] finishTutorial(int id) {
        return tutorialResponse(id, 2);
    }

    public static byte[] unlockGuide(int groupId, int type) {
        return guideResponse(10, groupId, type, 1, false);
    }

    public static byte[] finishGuide(TutorialGuideExcel excel, int type) {
        if (excel == null) return new byte[] {104, 1}; // retcode#13 = 1, matching the existing unknown-row policy.
        return guideResponse(4, excel.getId(), type, 2, true);
    }

    public static byte[] tutorials(Iterable<Tutorial> tutorials) {
        int size = 0;
        for (Tutorial tutorial : tutorials) size = Math.addExact(size, messageSize(15, tutorialSize(tutorial.getId(), tutorial.getStatusValue())));
        byte[] bytes = new byte[size];
        ProtoSink output = ProtoSink.newInstance(bytes, 0, size);
        try {
            for (Tutorial tutorial : tutorials) {
                header(output, 15, tutorialSize(tutorial.getId(), tutorial.getStatusValue()));
                writeTutorial(output, tutorial.getId(), tutorial.getStatusValue());
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native tutorial list", e);
        }
        output.checkNoSpaceLeft();
        return bytes;
    }

    public static byte[] guides(Iterable<TutorialGuide> guides) {
        int size = 0;
        for (TutorialGuide guide : guides) size = Math.addExact(size, messageSize(2, guideSize(guide.getId(), 0, guide.getStatusValue())));
        byte[] bytes = new byte[size];
        ProtoSink output = ProtoSink.newInstance(bytes, 0, size);
        try {
            for (TutorialGuide guide : guides) {
                header(output, 2, guideSize(guide.getId(), 0, guide.getStatusValue()));
                writeGuide(output, guide.getId(), 0, guide.getStatusValue());
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native tutorial guide list", e);
        }
        output.checkNoSpaceLeft();
        return bytes;
    }

    private static byte[] tutorialResponse(int id, int status) {
        int body = tutorialSize(id, status);
        byte[] bytes = new byte[messageSize(13, body)];
        ProtoSink output = ProtoSink.newInstance(bytes, 0, bytes.length);
        try {
            header(output, 13, body);
            writeTutorial(output, id, status);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native tutorial response", e);
        }
        output.checkNoSpaceLeft();
        return bytes;
    }

    private static byte[] guideResponse(int field, int id, int type, int status, boolean reward) {
        int body = guideSize(id, type, status);
        int size = messageSize(field, body);
        if (reward) size = Math.addExact(size, messageSize(10, 0));
        byte[] bytes = new byte[size];
        ProtoSink output = ProtoSink.newInstance(bytes, 0, size);
        try {
            header(output, field, body);
            writeGuide(output, id, type, status);
            if (reward) header(output, 10, 0); // Preserve LunarCore's existing empty reward; do not grant items.
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native tutorial guide response", e);
        }
        output.checkNoSpaceLeft();
        return bytes;
    }

    private static int tutorialSize(int id, int status) {
        return Math.addExact(ProtoSink.computeEnumSize(1, status), ProtoSink.computeUInt32Size(11, id));
    }

    private static void writeTutorial(ProtoSink output, int id, int status) throws IOException {
        output.writeEnum(1, status);
        output.writeUInt32(11, id);
    }

    private static int guideSize(int id, int type, int status) {
        return Math.addExact(ProtoSink.computeUInt32Size(1, id),
                Math.addExact(ProtoSink.computeEnumSize(4, type), ProtoSink.computeEnumSize(7, status)));
    }

    private static void writeGuide(ProtoSink output, int id, int type, int status) throws IOException {
        output.writeUInt32(1, id);
        output.writeEnum(4, type);
        output.writeEnum(7, status);
    }

    private static int messageSize(int field, int size) {
        return Math.addExact(ProtoSink.computeTagSize(field), Math.addExact(ProtoSink.computeUInt32SizeNoTag(size), size));
    }

    private static void header(ProtoSink output, int field, int size) throws IOException {
        output.writeUInt32NoTag((field << 3) | 2);
        output.writeUInt32NoTag(size);
    }
}
