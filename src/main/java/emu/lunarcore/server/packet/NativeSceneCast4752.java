package emu.lunarcore.server.packet;

import java.io.IOException;
import java.util.Arrays;

import it.unimi.dsi.fastutil.ints.IntLinkedOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/** Native fields absent from the retained typed scene-cast projection. */
public final class NativeSceneCast4752 {
    private NativeSceneCast4752() {
    }

    /** 4.8.51 SceneCastSkillCsReq #8 identifies assisted hit monsters, independently of #10. */
    public static IntSet readAssistTargets(byte[] bytes) throws IOException {
        IntSet entities = new IntLinkedOpenHashSet();
        ProtoSource input = ProtoSource.newInstance(bytes);
        while (true) {
            int tag = input.readTag();
            if (tag == 0) return entities;
            if (tag == (8 << 3)) {
                entities.add(input.readUInt32());
            } else if (tag == ((8 << 3) | 2)) {
                int previousLimit = input.pushLimit(input.readRawVarint32());
                try {
                    while (input.getBytesUntilLimit() > 0) entities.add(input.readUInt32());
                } finally {
                    input.popLimit(previousLimit);
                }
            } else if (!input.skipField(tag)) {
                return entities;
            }
        }
    }

    /** Report actual scene monsters entering this battle (4.8.51 SceneCastSkillScRsp #11 JFJPIJJDNDC: id=7, type=15). */
    public static byte[] withBattleMonsters(byte[] body, IntSet entities) {
        int added = 0;
        for (int id : entities) {
            int size = ProtoSink.computeUInt32Size(7, id) + ProtoSink.computeEnumSize(15, 1);
            added = Math.addExact(added, ProtoSink.computeTagSize(11)
                    + ProtoSink.computeUInt32SizeNoTag(size) + size);
        }
        byte[] bytes = Arrays.copyOf(body, Math.addExact(body.length, added));
        ProtoSink output = ProtoSink.newInstance(bytes, body.length, added);
        try {
            for (int id : entities) {
                int size = ProtoSink.computeUInt32Size(7, id) + ProtoSink.computeEnumSize(15, 1);
                output.writeUInt32NoTag((11 << 3) | 2); // monster_battle_info #11, length-delimited
                output.writeUInt32NoTag(size);
                output.writeUInt32(7, id);
                output.writeEnum(15, 1); // MONSTER_BATTLE_TYPE_TRIGGER_BATTLE
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native scene battle targets", e);
        }
        output.checkNoSpaceLeft();
        return bytes;
    }
}
