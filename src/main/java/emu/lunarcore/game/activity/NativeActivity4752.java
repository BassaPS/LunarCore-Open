package emu.lunarcore.game.activity;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.proto.ItemListOuterClass.ItemList;
import emu.lunarcore.server.packet.BasePacket;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/**
 * Exact 4.7.52 wire codecs for Login Bonus, 2x MultipleDrop, FightActivity, FeverTime,
 * FantasticStory, RogueEndless, and MaterialSubmit events.
 * Every field number verified against primary 4.7.52 protocol.pb & commands.json.
 */
public final class NativeActivity4752 {
    public static final int CMD_GET_LOGIN_ACTIVITY_CS_REQ = 2683;
    public static final int CMD_GET_LOGIN_ACTIVITY_SC_RSP = 2654;
    public static final int CMD_TAKE_LOGIN_ACTIVITY_REWARD_CS_REQ = 2696;
    public static final int CMD_TAKE_LOGIN_ACTIVITY_REWARD_SC_RSP = 2642;

    public static final int CMD_GET_MULTIPLE_DROP_INFO_CS_REQ = 4683;
    public static final int CMD_GET_MULTIPLE_DROP_INFO_SC_RSP = 4654;

    public static final int CMD_GET_FIGHT_ACTIVITY_DATA_CS_REQ = 3683;
    public static final int CMD_GET_FIGHT_ACTIVITY_DATA_SC_RSP = 3654;
    public static final int CMD_ENTER_FIGHT_ACTIVITY_STAGE_CS_REQ = 3642;
    public static final int CMD_ENTER_FIGHT_ACTIVITY_STAGE_SC_RSP = 3673;
    public static final int CMD_TAKE_FIGHT_ACTIVITY_REWARD_CS_REQ = 3633;
    public static final int CMD_TAKE_FIGHT_ACTIVITY_REWARD_SC_RSP = 3607;

    public static final int CMD_GET_FEVER_TIME_DATA_CS_REQ = 7155;
    public static final int CMD_GET_FEVER_TIME_DATA_SC_RSP = 7151;
    public static final int CMD_ENTER_FEVER_TIME_STAGE_CS_REQ = 7156;
    public static final int CMD_ENTER_FEVER_TIME_STAGE_SC_RSP = 7154;

    public static final int CMD_GET_FANTASTIC_STORY_DATA_CS_REQ = 4983;
    public static final int CMD_GET_FANTASTIC_STORY_DATA_SC_RSP = 4954;
    public static final int CMD_ENTER_FANTASTIC_STORY_CS_REQ = 4942;
    public static final int CMD_ENTER_FANTASTIC_STORY_SC_RSP = 4973;

    public static final int CMD_GET_ROGUE_ENDLESS_DATA_CS_REQ = 6006;
    public static final int CMD_GET_ROGUE_ENDLESS_DATA_SC_RSP = 6004;
    public static final int CMD_ENTER_ROGUE_ENDLESS_STAGE_CS_REQ = 6008;
    public static final int CMD_ENTER_ROGUE_ENDLESS_STAGE_SC_RSP = 6005;
    public static final int CMD_TAKE_ROGUE_ENDLESS_POINT_REWARD_CS_REQ = 6009;
    public static final int CMD_TAKE_ROGUE_ENDLESS_POINT_REWARD_SC_RSP = 6003;
    public static final int CMD_TAKE_ROGUE_ENDLESS_ALL_BONUS_CS_REQ = 6010;
    public static final int CMD_TAKE_ROGUE_ENDLESS_ALL_BONUS_SC_RSP = 6002;

    public static final int CMD_GET_MATERIAL_SUBMIT_DATA_CS_REQ = 2688;
    public static final int CMD_GET_MATERIAL_SUBMIT_DATA_SC_RSP = 2700;
    public static final int CMD_SUBMIT_MATERIAL_CS_REQ = 2622;
    public static final int CMD_SUBMIT_MATERIAL_SC_RSP = 2653;
    public static final int CMD_TAKE_MATERIAL_REWARD_CS_REQ = 2656;
    public static final int CMD_TAKE_MATERIAL_REWARD_SC_RSP = 2645;

    private NativeActivity4752() {}

    @FunctionalInterface
    private interface Body { void write(ProtoSink out) throws IOException; }

    private static byte[] encode(Body body) {
        var baos = new ByteArrayOutputStream();
        try { body.write(ProtoSink.newInstance(baos)); }
        catch (IOException e) { throw new IllegalStateException("Failed to encode NativeActivity4752", e); }
        return baos.toByteArray();
    }

    private static void child(ProtoSink out, int field, byte[] body) throws IOException {
        out.writeUInt32NoTag((field << 3) | 2);
        out.writeUInt32NoTag(body.length);
        out.writeRawBytes(body);
    }

    public static BasePacket packet(int cmdId, byte[] body) {
        return new BasePacket(cmdId) { { setData(body); } };
    }

    // ---- Parsers ----

    public record LoginRewardReq(int id, int takeDay) {}

    public static LoginRewardReq parseTakeLoginReward(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int id = 0, day = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (3 << 3)) id = in.readUInt32();
            else if (tag == (14 << 3)) day = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new LoginRewardReq(id, day);
    }

    public record FightStageReq(int groupId, int difficulty, List<Integer> avatarIds, List<Integer> buffIds) {}

    public static FightStageReq parseEnterFightStage(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int groupId = 0, diff = 0;
        List<Integer> avatars = new ArrayList<>(), buffs = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3;
            int wt = tag & 7;
            if (f == 2) readUIntList(in, wt, buffs);
            else if (f == 4 && wt == 0) diff = in.readUInt32();
            else if (f == 8 && wt == 0) groupId = in.readUInt32();
            else if (f == 13) readUIntList(in, wt, avatars);
            else if (!in.skipField(tag)) break;
        }
        return new FightStageReq(groupId, diff, avatars, buffs);
    }

    public record FightRewardReq(int groupId, int difficulty) {}

    public static FightRewardReq parseTakeFightReward(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int diff = 0, groupId = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (8 << 3)) diff = in.readUInt32();
            else if (tag == (12 << 3)) groupId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new FightRewardReq(groupId, diff);
    }

    public record FeverStageReq(int id, int buff1, int buff2, List<Integer> avatarIds) {}

    public static FeverStageReq parseEnterFeverStage(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int id = 0, b1 = 0, b2 = 0;
        List<Integer> avatars = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (3 << 3)) b1 = in.readUInt32();
            else if (tag == (4 << 3)) b2 = in.readUInt32();
            else if (tag == (11 << 3)) id = in.readUInt32();
            else if (tag == ((6 << 3) | 2)) {
                int len = in.readLength();
                int lim = in.pushLimit(len);
                while (!in.isAtEnd()) {
                    int t2 = in.readTag();
                    if (t2 == 0) break;
                    if (t2 == (2 << 3)) avatars.add(in.readUInt32());
                    else if (!in.skipField(t2)) break;
                }
                in.popLimit(lim);
            } else if (!in.skipField(tag)) break;
        }
        return new FeverStageReq(id, b1, b2, avatars);
    }

    public record FantasticStageReq(int klId, int battleId, List<Integer> avatarIds, List<Integer> buffIds) {}

    public static FantasticStageReq parseEnterFantasticStage(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int klId = 0, battleId = 0;
        List<Integer> avatars = new ArrayList<>(), buffs = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3;
            int wt = tag & 7;
            if (f == 6 && wt == 2) {
                int len = in.readLength();
                int lim = in.pushLimit(len);
                while (!in.isAtEnd()) {
                    int t2 = in.readTag();
                    if (t2 == 0) break;
                    if (t2 == (9 << 3)) avatars.add(in.readUInt32());
                    else if (!in.skipField(t2)) break;
                }
                in.popLimit(lim);
            } else if (f == 7) readUIntList(in, wt, buffs);
            else if (f == 11 && wt == 0) klId = in.readUInt32();
            else if (f == 15 && wt == 0) battleId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new FantasticStageReq(klId, battleId, avatars, buffs);
    }

    public static int parseSingleUInt32(byte[] data, int fieldNum) throws IOException {
        var in = ProtoSource.newInstance(data);
        int v = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (fieldNum << 3)) v = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return v;
    }

    public record RogueEndlessStageReq(int stageId, List<Integer> avatarIds) {}

    public static RogueEndlessStageReq parseEnterRogueEndlessStage(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int stageId = 0;
        List<Integer> avatars = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (15 << 3)) stageId = in.readUInt32();
            else if (tag == ((14 << 3) | 2)) {
                int len = in.readLength();
                int lim = in.pushLimit(len);
                while (!in.isAtEnd()) {
                    int t2 = in.readTag();
                    if (t2 == 0) break;
                    if (t2 == (7 << 3)) avatars.add(in.readUInt32());
                    else if (!in.skipField(t2)) break;
                }
                in.popLimit(lim);
            } else if (!in.skipField(tag)) break;
        }
        return new RogueEndlessStageReq(stageId, avatars);
    }

    private static void readUIntList(ProtoSource in, int wt, List<Integer> out) throws IOException {
        if (wt == 0) out.add(in.readUInt32());
        else if (wt == 2) {
            int len = in.readLength();
            int lim = in.pushLimit(len);
            while (!in.isAtEnd()) out.add(in.readUInt32());
            in.popLimit(lim);
        }
    }

    // ---- Encoders ----

    /** GetLoginActivityScRsp (2654): 1=repeated OMNDOECFBEA(2=loginDays, 3=claimedDays, 8=id, 12=panelId), 6=retcode */
    public static byte[] getLoginActivityRsp(int retcode, List<ActivityManager.LoginStatus> list) {
        return encode(out -> {
            for (var s : list) {
                child(out, 1, encode(item -> {
                    if (s.loginDays() > 0) item.writeUInt32(2, s.loginDays());
                    for (int d : s.claimedDays()) item.writeUInt32(3, d);
                    item.writeUInt32(8, s.id());
                }));
            }
            if (retcode != 0) out.writeUInt32(6, retcode);
        });
    }

    /** TakeLoginActivityRewardScRsp (2642): 1=reward, 2=id, 4=takeDays, 6=retcode */
    public static byte[] takeLoginActivityRewardRsp(int retcode, int id, int takeDay, List<GameItem> rewards) {
        return encode(out -> {
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(1, toItemList(rewards));
            if (id > 0) out.writeUInt32(2, id);
            if (takeDay > 0) out.writeUInt32(4, takeDay);
            if (retcode != 0) out.writeUInt32(6, retcode);
        });
    }

    /** GetMultipleDropInfoScRsp (4654): 5=repeated BMJHAHOLEGH(6=id, 7=remaining, 9=totalCount), 7=retcode */
    public static byte[] getMultipleDropInfoRsp(int retcode, List<ActivityManager.MultipleDropStatus> list) {
        return encode(out -> {
            for (var s : list) {
                child(out, 5, encode(row -> {
                    row.writeUInt32(6, s.id());
                    row.writeUInt32(7, s.remaining());
                    row.writeUInt32(9, s.total());
                }));
            }
            if (retcode != 0) out.writeUInt32(7, retcode);
        });
    }

    /** GetFightActivityDataScRsp (3654): 3=retcode, 4=open, 5=worldLevel, 9=repeated group */
    public static byte[] getFightActivityDataRsp(int retcode, int worldLevel, ActivityProgress p) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(3, retcode);
            out.writeBool(4, true);
            out.writeUInt32(5, worldLevel);
            for (var e : p.fightClearedDifficulty.entrySet()) {
                int gid = e.getKey();
                int diff = e.getValue();
                var claimed = p.fightClaimedRewards.getOrDefault(gid, java.util.Set.of());
                child(out, 9, encode(g -> {
                    for (int cd : claimed) g.writeUInt32(2, cd);
                    g.writeUInt32(5, diff);
                    g.writeUInt32(9, gid);
                }));
            }
        });
    }

    /** EnterFightActivityStageScRsp (3673): 3=groupId, 6=retcode, 7=difficulty, 15=battleInfo */
    public static byte[] enterFightActivityStageRsp(int retcode, int groupId, int difficulty, Battle battle) {
        return encode(out -> {
            if (groupId > 0) out.writeUInt32(3, groupId);
            if (retcode != 0) out.writeUInt32(6, retcode);
            if (difficulty > 0) out.writeUInt32(7, difficulty);
            if (battle != null) out.writeMessage(15, battle.toProto());
        });
    }

    /** TakeFightActivityRewardScRsp (3607): 4=retcode, 7=difficulty, 9=groupId, 12=reward */
    public static byte[] takeFightActivityRewardRsp(int retcode, int groupId, int difficulty, List<GameItem> rewards) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(4, retcode);
            if (difficulty > 0) out.writeUInt32(7, difficulty);
            if (groupId > 0) out.writeUInt32(9, groupId);
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(12, toItemList(rewards));
        });
    }

    /** GetFeverTimeActivityDataScRsp (7151): 1=retcode, 6=repeated stages(3=id, 8=bestScore) */
    public static byte[] getFeverTimeDataRsp(int retcode, Map<Integer, Integer> bestScores) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            for (var entry : ActivityEventGameData.get().feverTimeStages().values()) {
                int best = bestScores.getOrDefault(entry.id(), 0);
                child(out, 6, encode(s -> {
                    s.writeUInt32(3, entry.id());
                    if (best > 0) s.writeUInt32(8, best);
                }));
            }
        });
    }

    /** EnterFeverTimeActivityStageScRsp (7154): 3=id, 4=battleInfo, 8=retcode */
    public static byte[] enterFeverTimeStageRsp(int retcode, int id, Battle battle) {
        return encode(out -> {
            if (id > 0) out.writeUInt32(3, id);
            if (battle != null) out.writeMessage(4, battle.toProto());
            if (retcode != 0) out.writeUInt32(8, retcode);
        });
    }

    /** GetFantasticStoryActivityDataScRsp (4954): 6=GCFDJCPFOGG(10=klId), 11=retcode */
    public static byte[] getFantasticStoryDataRsp(int retcode, int klId) {
        return encode(out -> {
            child(out, 6, encode(d -> {
                if (klId > 0) d.writeUInt32(10, klId);
            }));
            if (retcode != 0) out.writeUInt32(11, retcode);
        });
    }

    /** EnterFantasticStoryActivityStageScRsp (4973): 4=klId, 6=battleInfo, 8=retcode, 13=battleId */
    public static byte[] enterFantasticStoryStageRsp(int retcode, int klId, int battleId, Battle battle) {
        return encode(out -> {
            if (klId > 0) out.writeUInt32(4, klId);
            if (battle != null) out.writeMessage(6, battle.toProto());
            if (retcode != 0) out.writeUInt32(8, retcode);
            if (battleId > 0) out.writeUInt32(13, battleId);
        });
    }

    /** GetRogueEndlessActivityDataScRsp (6004): 7=points, 8=retcode, 12=claimedLevels */
    public static byte[] getRogueEndlessDataRsp(int retcode, int points, Collection<Integer> claimedLevels) {
        return encode(out -> {
            if (points > 0) out.writeUInt32(7, points);
            if (retcode != 0) out.writeUInt32(8, retcode);
            if (claimedLevels != null) {
                for (int lv : claimedLevels) out.writeUInt32(12, lv);
            }
        });
    }

    /** EnterRogueEndlessActivityStageScRsp (6005): 8=retcode, 11=battleInfo */
    public static byte[] enterRogueEndlessStageRsp(int retcode, Battle battle) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(8, retcode);
            if (battle != null) out.writeMessage(11, battle.toProto());
        });
    }

    /** TakeRogueEndlessActivityPointRewardScRsp (6003): 1=points, 3=claimedLevels, 6=level, 12=reward, 14=retcode */
    public static byte[] takeRogueEndlessPointRewardRsp(int retcode, int level, int points, Collection<Integer> claimed, List<GameItem> rewards) {
        return encode(out -> {
            if (points > 0) out.writeUInt32(1, points);
            if (claimed != null) for (int lv : claimed) out.writeUInt32(3, lv);
            if (level > 0) out.writeUInt32(6, level);
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(12, toItemList(rewards));
            if (retcode != 0) out.writeUInt32(14, retcode);
        });
    }

    /** TakeRogueEndlessActivityAllBonusRewardScRsp (6002): 2=claimedLevels, 3=points, 5=retcode, 15=reward */
    public static byte[] takeRogueEndlessAllBonusRsp(int retcode, int points, Collection<Integer> claimed, List<GameItem> rewards) {
        return encode(out -> {
            if (claimed != null) for (int lv : claimed) out.writeUInt32(2, lv);
            if (points > 0) out.writeUInt32(3, points);
            if (retcode != 0) out.writeUInt32(5, retcode);
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(15, toItemList(rewards));
        });
    }

    /** GetMaterialSubmitActivityDataScRsp (2700): 5=retcode, 13=repeated item(5=id, 9=submitted, 12=claimed) */
    public static byte[] getMaterialSubmitDataRsp(int retcode, ActivityProgress p) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(5, retcode);
            for (int id : p.materialSubmittedIds) {
                boolean claimed = p.materialClaimedIds.contains(id);
                child(out, 13, encode(row -> {
                    row.writeUInt32(5, id);
                    row.writeBool(9, true);
                    if (claimed) row.writeBool(12, true);
                }));
            }
        });
    }

    /** SubmitMaterialSubmitActivityMaterialScRsp (2653): 7=item, 11=retcode */
    public static byte[] submitMaterialRsp(int retcode, int id, boolean claimed) {
        return encode(out -> {
            if (id > 0) {
                child(out, 7, encode(row -> {
                    row.writeUInt32(5, id);
                    row.writeBool(9, true);
                    if (claimed) row.writeBool(12, true);
                }));
            }
            if (retcode != 0) out.writeUInt32(11, retcode);
        });
    }

    /** TakeMaterialSubmitActivityRewardScRsp (2645): 6=retcode, 9=reward, 15=id */
    public static byte[] takeMaterialRewardRsp(int retcode, int id, List<GameItem> rewards) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(6, retcode);
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(9, toItemList(rewards));
            if (id > 0) out.writeUInt32(15, id);
        });
    }

    private static ItemList toItemList(List<GameItem> items) {
        var list = ItemList.newInstance();
        for (var i : items) list.addItemList(i.toProto());
        return list;
    }
}
