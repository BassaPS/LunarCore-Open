package emu.lunarcore.server.packet;

import java.io.IOException;

import emu.lunarcore.proto.QuestOuterClass.Quest;
import us.hebi.quickbuf.ProtoSink;

/** Current wire representation of the existing quest query, without changing quest state. */
public final class NativeQuestData4752 {
    // 4.8.51 GetQuestDataScRsp (901): quest_list=10; Quest: finish_time=1, progress=7, id=9, status=13
    private static final int QUEST_LIST = 10;
    private static final int FINISH_TIME = 1;
    private static final int PROGRESS = 7;
    private static final int ID = 9;
    private static final int STATUS = 13;

    private NativeQuestData4752() {
    }

    public static byte[] encode(Iterable<Quest> quests) {
        int size = 0;
        for (Quest quest : quests) {
            int bodySize = questSize(quest);
            size = Math.addExact(size, ProtoSink.computeTagSize(QUEST_LIST));
            size = Math.addExact(size, ProtoSink.computeUInt32SizeNoTag(bodySize));
            size = Math.addExact(size, bodySize);
        }
        byte[] bytes = new byte[size];
        ProtoSink output = ProtoSink.newInstance(bytes, 0, size);
        try {
            for (Quest quest : quests) {
                output.writeUInt32NoTag((QUEST_LIST << 3) | 2);
                output.writeUInt32NoTag(questSize(quest));
                if (quest.hasProgress()) output.writeUInt32(PROGRESS, quest.getProgress());
                if (quest.hasFinishTime()) output.writeInt64(FINISH_TIME, quest.getFinishTime());
                if (quest.hasStatus()) output.writeEnum(STATUS, quest.getStatus().getNumber());
                if (quest.hasId()) output.writeUInt32(ID, quest.getId());
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native quest data", e);
        }
        output.checkNoSpaceLeft();
        return bytes;
    }

    private static int questSize(Quest quest) {
        if (quest.hasParams() && quest.getParams().length() != 0) {
            throw new UnsupportedOperationException("4.7.52 quest params have no verified native field");
        }
        int size = 0;
        if (quest.hasProgress()) size = Math.addExact(size, ProtoSink.computeUInt32Size(PROGRESS, quest.getProgress()));
        if (quest.hasFinishTime()) size = Math.addExact(size, ProtoSink.computeInt64Size(FINISH_TIME, quest.getFinishTime()));
        if (quest.hasStatus()) size = Math.addExact(size, ProtoSink.computeEnumSize(STATUS, quest.getStatus().getNumber()));
        if (quest.hasId()) size = Math.addExact(size, ProtoSink.computeUInt32Size(ID, quest.getId()));
        return size;
    }
}
