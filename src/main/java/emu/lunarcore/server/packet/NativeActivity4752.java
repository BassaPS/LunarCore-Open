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

    /** 4.8.51 GetDailyActiveInfoScRsp (3301): 2=retcode, 10=repeated DailyActivityInfo(4=world_level,7=point,11=level,14=is_has_taken), 13=daily_active_point, 15=packed quest_ids. */
    public static byte[] encodeDailyActiveInfoScRsp(Player player) {
        ActivityManager mgr = player.getActivityManager();
        int point = mgr.getDailyActivePoint();
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            for (int level = 1; level <= 5; level++) {
                var cfg = ActivityManager.findDailyConfig(player.getWorldLevel(), level);
                int reqPoint = cfg != null ? cfg.DailyActivePoint : level * 100;
                byte[] entry = encodeDailyLevel(level, reqPoint, player.getWorldLevel(), mgr.isDailyLevelClaimed(level));
                writeLengthDelimited(out, 10, entry);
            }
            if (point > 0) out.writeUInt32(13, point);
            writePackedUInt32(out, 15, ActivityManager.DAILY_QUEST_IDS);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native GetDailyActiveInfoScRsp", e);
        }
        return bytes.toByteArray();
    }

    /** 4.8.51 DailyActiveInfoNotify: 9=daily_active_point, 10=repeated DailyActivityInfo, 13=packed quest_ids. */
    public static byte[] encodeDailyActiveInfoNotify(Player player) {
        ActivityManager mgr = player.getActivityManager();
        int point = mgr.getDailyActivePoint();
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            if (point > 0) out.writeUInt32(9, point);
            for (int level = 1; level <= 5; level++) {
                var cfg = ActivityManager.findDailyConfig(player.getWorldLevel(), level);
                int reqPoint = cfg != null ? cfg.DailyActivePoint : level * 100;
                byte[] entry = encodeDailyLevel(level, reqPoint, player.getWorldLevel(), mgr.isDailyLevelClaimed(level));
                writeLengthDelimited(out, 10, entry);
            }
            writePackedUInt32(out, 13, ActivityManager.DAILY_QUEST_IDS);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native DailyActiveInfoNotify", e);
        }
        return bytes.toByteArray();
    }

    /** 4.8.51 TakeApRewardCsReq: 10=level. */
    public static int decodeTakeApRewardCsReq(byte[] data) {
        if (data == null || data.length == 0) return 0;
        var source = ProtoSource.newInstance(data);
        int level = 0;
        try {
            int tag;
            while ((tag = source.readTag()) != 0) {
                if (tag == (10 << 3)) level = source.readUInt32();
                else source.skipField(tag);
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid TakeApRewardCsReq", e);
        }
        return level;
    }

    /** 4.8.51 TakeApRewardScRsp: 4=level, 11=ItemList, 15=retcode. */
    public static byte[] encodeTakeApRewardScRsp(int level, Collection<GameItem> rewards, int retcode) {
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            if (level > 0) out.writeUInt32(4, level);
            NativeItemList4752.writeField(out, 11, rewards);
            if (retcode != 0) out.writeUInt32(15, retcode);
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

    /** 4.8.51 TakeQuestRewardCsReq: 15=repeated/packed quest_id_list. */
    public static List<Integer> decodeTakeQuestRewardCsReq(byte[] data) {
        var result = new ArrayList<Integer>();
        if (data == null || data.length == 0) return result;
        var source = ProtoSource.newInstance(data);
        try {
            int tag;
            while ((tag = source.readTag()) != 0) {
                if (tag == (15 << 3)) {
                    result.add(source.readUInt32());
                } else if (tag == ((15 << 3) | 2)) {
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

    /** 4.8.51 TakeQuestRewardScRsp: 2=retcode, 11=succ_quest_id_list, 12=ItemList, 13=quest_id_list. */
    public static byte[] encodeTakeQuestRewardScRsp(List<Integer> succIds, List<Integer> reqIds, Collection<GameItem> rewards, int retcode) {
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            if (retcode != 0) out.writeUInt32(2, retcode);
            writePackedUInt32(out, 11, succIds);
            NativeItemList4752.writeField(out, 12, rewards);
            writePackedUInt32(out, 13, reqIds);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native TakeQuestRewardScRsp", e);
        }
        return bytes.toByteArray();
    }

    /** 4.8.51 GetTrialActivityDataScRsp: 6=PAALDKHKOLE(3=enhanced_id,15=avatar_id), 7=activity_stage_id, 8=retcode, 14=TrialActivityInfo(1=stage_id,13=taken_reward). */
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
                writeLengthDelimited(out, 14, encodeTrialInfo(stageId, taken));
                AvatarDemoExcel demo = GameData.getAvatarDemoExcelMap().get(stageId);
                if (demo != null && demo.getAvatarID() > 0 && seenAvatars.add(demo.getAvatarID())) {
                    writeLengthDelimited(out, 6, encodeTrialAvatarEntry(demo.getAvatarID(), 0));
                }
            }
            var trial = player.getInstance(TrialInstance.class);
            if (trial != null && trial.getStageId() > 0) {
                out.writeUInt32(7, trial.getStageId());
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native GetTrialActivityDataScRsp", e);
        }
        return bytes.toByteArray();
    }

    /** 4.8.51 TakeTrialActivityRewardCsReq: 6=stage_id. */
    public static int decodeTakeTrialActivityRewardCsReq(byte[] data) {
        if (data == null || data.length == 0) return 0;
        var source = ProtoSource.newInstance(data);
        int stageId = 0;
        try {
            int tag;
            while ((tag = source.readTag()) != 0) {
                if (tag == (6 << 3)) stageId = source.readUInt32();
                else source.skipField(tag);
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid TakeTrialActivityRewardCsReq", e);
        }
        return stageId;
    }

    /** 4.8.51 TakeTrialActivityRewardScRsp: 9=stage_id, 11=ItemList, 15=retcode. */
    public static byte[] encodeTakeTrialActivityRewardScRsp(int stageId, Collection<GameItem> rewards, int retcode) {
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        try {
            if (stageId > 0) out.writeUInt32(9, stageId);
            NativeItemList4752.writeField(out, 11, rewards);
            if (retcode != 0) out.writeUInt32(15, retcode);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native TakeTrialActivityRewardScRsp", e);
        }
        return bytes.toByteArray();
    }

    private static byte[] encodeDailyLevel(int level, int point, int worldLevel, boolean taken) throws IOException {
        // 4.8.51 DailyActivityInfo: 4=world_level, 7=point, 11=level, 14=is_has_taken
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        if (worldLevel > 0) out.writeUInt32(4, worldLevel);
        if (point > 0) out.writeUInt32(7, point);
        if (level > 0) out.writeUInt32(11, level);
        if (taken) out.writeBool(14, true);
        return bytes.toByteArray();
    }

    private static byte[] encodeTrialInfo(int stageId, boolean takenReward) throws IOException {
        // 4.8.51 TrialActivityInfo: 1=stage_id, 13=taken_reward
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        if (stageId > 0) out.writeUInt32(1, stageId);
        if (takenReward) out.writeBool(13, true);
        return bytes.toByteArray();
    }

    private static byte[] encodeTrialAvatarEntry(int avatarId, int enhancedId) throws IOException {
        // 4.8.51 PAALDKHKOLE: 3=enhanced_id, 15=avatar_id
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        if (enhancedId > 0) out.writeUInt32(3, enhancedId);
        if (avatarId > 0) out.writeUInt32(15, avatarId);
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
