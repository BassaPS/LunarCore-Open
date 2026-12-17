package emu.lunarcore.server.packet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;

import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.AvatarDemoExcel;
import emu.lunarcore.game.activity.ActivityManager;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.trial.TrialInstance;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/** Native 4.7.52 wire codecs for DailyActive, Quest finish/reward, and TrialActivity. */
public final class NativeActivity4752 {
    private NativeActivity4752() {}

    public record FinishQuestRequest(int propId, int questId, int groupId) {}

    /** GetDailyActiveInfoScRsp: 3=daily_active_point, 5=repeated DailyActivityInfo(3=point,5=level,8=world_level,14=is_has_taken), 10=packed quest_ids, 12=retcode. */
    public static byte[] encodeDailyActiveInfoScRsp(Player player) {
        ActivityManager mgr = player.getActivityManager();
        int point = mgr.getDailyActivePoint();
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            if (point > 0) out.writeUInt32(3, point);
            for (int level = 1; level <= 5; level++) {
                var cfg = ActivityManager.findDailyConfig(player.getWorldLevel(), level);
                int reqPoint = cfg != null ? cfg.DailyActivePoint : level * 100;
                byte[] entry = encodeDailyLevel(level, reqPoint, player.getWorldLevel(), mgr.isDailyLevelClaimed(level));
                writeLengthDelimited(out, 5, entry);
            }
            writePackedUInt32(out, 10, ActivityManager.DAILY_QUEST_IDS);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native GetDailyActiveInfoScRsp", e);
        }
        return bytes.toByteArray();
    }

    /** DailyActiveInfoNotify: 6=packed quest_ids, 7=repeated DailyActivityInfo, 12=daily_active_point. */
    public static byte[] encodeDailyActiveInfoNotify(Player player) {
        ActivityManager mgr = player.getActivityManager();
        int point = mgr.getDailyActivePoint();
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            writePackedUInt32(out, 6, ActivityManager.DAILY_QUEST_IDS);
            for (int level = 1; level <= 5; level++) {
                var cfg = ActivityManager.findDailyConfig(player.getWorldLevel(), level);
                int reqPoint = cfg != null ? cfg.DailyActivePoint : level * 100;
                byte[] entry = encodeDailyLevel(level, reqPoint, player.getWorldLevel(), mgr.isDailyLevelClaimed(level));
                writeLengthDelimited(out, 7, entry);
            }
            if (point > 0) out.writeUInt32(12, point);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native DailyActiveInfoNotify", e);
        }
        return bytes.toByteArray();
    }

    /** TakeApRewardCsReq: 7=level. */
    public static int decodeTakeApRewardCsReq(byte[] data) {
        if (data == null || data.length == 0) return 0;
        var source = ProtoSource.newInstance(data);
        int level = 0;
        try {
            int tag;
            while ((tag = source.readTag()) != 0) {
                if (tag == (7 << 3)) level = source.readUInt32();
                else source.skipField(tag);
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid TakeApRewardCsReq", e);
        }
        return level;
    }

    /** TakeApRewardScRsp: 7=retcode, 12=ItemList, 15=level. */
    public static byte[] encodeTakeApRewardScRsp(int level, Collection<GameItem> rewards, int retcode) {
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            if (retcode != 0) out.writeUInt32(7, retcode);
            NativeItemList4752.writeField(out, 12, rewards);
            if (level > 0) out.writeUInt32(15, level);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native TakeApRewardScRsp", e);
        }
        return bytes.toByteArray();
    }

    /** FinishQuestCsReq: 4=prop_id, 8=quest_id, 13=group_id. */
    public static FinishQuestRequest decodeFinishQuestCsReq(byte[] data) {
        if (data == null || data.length == 0) return new FinishQuestRequest(0, 0, 0);
        var source = ProtoSource.newInstance(data);
        int propId = 0, questId = 0, groupId = 0;
        try {
            int tag;
            while ((tag = source.readTag()) != 0) {
                switch (tag) {
                    case (4 << 3) -> propId = source.readUInt32();
                    case (8 << 3) -> questId = source.readUInt32();
                    case (13 << 3) -> groupId = source.readUInt32();
                    default -> source.skipField(tag);
                }
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid FinishQuestCsReq", e);
        }
        return new FinishQuestRequest(propId, questId, groupId);
    }

    /** FinishQuestScRsp: 12=retcode. */
    public static byte[] encodeFinishQuestScRsp(int retcode) {
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            if (retcode != 0) out.writeUInt32(12, retcode);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native FinishQuestScRsp", e);
        }
        return bytes.toByteArray();
    }

    /** TakeQuestRewardCsReq: 5=repeated/packed quest_id_list. */
    public static List<Integer> decodeTakeQuestRewardCsReq(byte[] data) {
        var result = new ArrayList<Integer>();
        if (data == null || data.length == 0) return result;
        var source = ProtoSource.newInstance(data);
        try {
            int tag;
            while ((tag = source.readTag()) != 0) {
                if (tag == (5 << 3)) {
                    result.add(source.readUInt32());
                } else if (tag == ((5 << 3) | 2)) {
                    int len = source.readRawVarint32();
                    int limit = source.pushLimit(len);
                    while (!source.isAtEnd()) result.add(source.readUInt32());
                    source.popLimit(limit);
                } else {
                    source.skipField(tag);
                }
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid TakeQuestRewardCsReq", e);
        }
        return result;
    }

    /** TakeQuestRewardScRsp: 2=succ_quest_id_list, 11=ItemList, 12=retcode, 13=quest_id_list. */
    public static byte[] encodeTakeQuestRewardScRsp(List<Integer> succIds, List<Integer> reqIds, Collection<GameItem> rewards, int retcode) {
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            writePackedUInt32(out, 2, succIds);
            NativeItemList4752.writeField(out, 11, rewards);
            if (retcode != 0) out.writeUInt32(12, retcode);
            writePackedUInt32(out, 13, reqIds);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native TakeQuestRewardScRsp", e);
        }
        return bytes.toByteArray();
    }

    /** GetTrialActivityDataScRsp: 8=TrialActivityInfo(4=taken_reward,13=stage_id), 9=PAALDKHKOLE(2=avatar_id,7=enhanced_id), 12=retcode, 13=activity_stage_id. */
    public static byte[] encodeTrialActivityDataScRsp(Player player) {
        var progress = player.getActivityManager().getProgress();
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            var stageIds = new ArrayList<>(progress.clearedTrialStageIds);
            Collections.sort(stageIds);
            var seenAvatars = new HashSet<Integer>();
            for (int stageId : stageIds) {
                boolean taken = progress.claimedTrialRewardStageIds.contains(stageId);
                writeLengthDelimited(out, 8, encodeTrialInfo(stageId, taken));
                AvatarDemoExcel demo = GameData.getAvatarDemoExcelMap().get(stageId);
                if (demo != null && demo.getAvatarID() > 0 && seenAvatars.add(demo.getAvatarID())) {
                    writeLengthDelimited(out, 9, encodeTrialAvatarEntry(demo.getAvatarID(), 0));
                }
            }
            var trial = player.getInstance(TrialInstance.class);
            if (trial != null && trial.getStageId() > 0) {
                out.writeUInt32(13, trial.getStageId());
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native GetTrialActivityDataScRsp", e);
        }
        return bytes.toByteArray();
    }

    /** TakeTrialActivityRewardCsReq: 12=stage_id. */
    public static int decodeTakeTrialActivityRewardCsReq(byte[] data) {
        if (data == null || data.length == 0) return 0;
        var source = ProtoSource.newInstance(data);
        int stageId = 0;
        try {
            int tag;
            while ((tag = source.readTag()) != 0) {
                if (tag == (12 << 3)) stageId = source.readUInt32();
                else source.skipField(tag);
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid TakeTrialActivityRewardCsReq", e);
        }
        return stageId;
    }

    /** TakeTrialActivityRewardScRsp: 2=ItemList, 9=stage_id, 12=retcode. */
    public static byte[] encodeTakeTrialActivityRewardScRsp(int stageId, Collection<GameItem> rewards, int retcode) {
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            NativeItemList4752.writeField(out, 2, rewards);
            if (stageId > 0) out.writeUInt32(9, stageId);
            if (retcode != 0) out.writeUInt32(12, retcode);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native TakeTrialActivityRewardScRsp", e);
        }
        return bytes.toByteArray();
    }

    private static byte[] encodeDailyLevel(int level, int point, int worldLevel, boolean taken) throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        if (point > 0) out.writeUInt32(3, point);
        if (level > 0) out.writeUInt32(5, level);
        if (worldLevel > 0) out.writeUInt32(8, worldLevel);
        if (taken) out.writeBool(14, true);
        return bytes.toByteArray();
    }

    private static byte[] encodeTrialInfo(int stageId, boolean takenReward) throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        if (takenReward) out.writeBool(4, true);
        if (stageId > 0) out.writeUInt32(13, stageId);
        return bytes.toByteArray();
    }

    private static byte[] encodeTrialAvatarEntry(int avatarId, int enhancedId) throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        if (avatarId > 0) out.writeUInt32(2, avatarId);
        if (enhancedId > 0) out.writeUInt32(7, enhancedId);
        return bytes.toByteArray();
    }

    private static void writePackedUInt32(ProtoSink out, int field, List<Integer> values) throws IOException {
        if (values == null || values.isEmpty()) return;
        var body = new ByteArrayOutputStream();
        var sink = ProtoSink.newInstance(body);
        for (int v : values) sink.writeUInt32NoTag(v);
        writeLengthDelimited(out, field, body.toByteArray());
    }

    private static void writeLengthDelimited(ProtoSink out, int field, byte[] payload) throws IOException {
        out.writeUInt32NoTag((field << 3) | 2);
        out.writeUInt32NoTag(payload.length);
        out.writeRawBytes(payload);
    }
}
