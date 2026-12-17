package emu.lunarcore.game.memoir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.memoir.MemoirProgress.*;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.NativeItemList4752;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/**
 * Exact 4.7.54 wire codecs for the 4 permanent Conventional Memoir (常時略伝) events:
 * DrinkMaker (6981-7000), Heliobus (5804-5896), Museum (4304-4400), AetherDivide (4801-4850).
 * Every CmdID and field number verified directly against StarRail_4.7.dev/DUMP/StarRail.proto.
 */
public final class NativeMemoir4752 {
    // ---- DrinkMaker CmdIDs ----
    public static final int CMD_DRINK_CHEERS_MAKE_CS_REQ = 6981;
    public static final int CMD_DRINK_CHEERS_GET_DATA_SC_RSP = 6982;
    public static final int CMD_DRINK_UPDATE_TIPS_NOTIFY = 6983;
    public static final int CMD_DRINK_DAY_END_NOTIFY = 6985;
    public static final int CMD_GET_DRINK_MAKER_DATA_CS_REQ = 6986;
    public static final int CMD_DRINK_CHEERS_MAKE_SC_RSP = 6987;
    public static final int CMD_DRINK_CHALLENGE_SC_RSP = 6988;
    public static final int CMD_DRINK_CHEERS_NEXT_GROUP_CS_REQ = 6989;
    public static final int CMD_DRINK_CHEERS_GET_DATA_CS_REQ = 6990;
    public static final int CMD_DRINK_CHALLENGE_CS_REQ = 6991;
    public static final int CMD_MAKE_DRINK_SC_RSP = 6992;
    public static final int CMD_END_DRINK_SEQUENCE_CS_REQ = 6994;
    public static final int CMD_END_DRINK_SEQUENCE_SC_RSP = 6995;
    public static final int CMD_MAKE_MISSION_DRINK_SC_RSP = 6996;
    public static final int CMD_MAKE_MISSION_DRINK_CS_REQ = 6997;
    public static final int CMD_MAKE_DRINK_CS_REQ = 6998;
    public static final int CMD_GET_DRINK_MAKER_DATA_SC_RSP = 6999;
    public static final int CMD_DRINK_CHEERS_NEXT_GROUP_SC_RSP = 7000;

    // ---- Heliobus CmdIDs ----
    public static final int CMD_HELIOBUS_SELECT_SKILL_CS_REQ = 5804;
    public static final int CMD_HELIOBUS_SNS_LIKE_CS_REQ = 5807;
    public static final int CMD_HELIOBUS_SNS_UPDATE_NOTIFY = 5808;
    public static final int CMD_HELIOBUS_UPGRADE_LEVEL_SC_RSP = 5812;
    public static final int CMD_HELIOBUS_SNS_COMMENT_CS_REQ = 5826;
    public static final int CMD_HELIOBUS_SNS_POST_SC_RSP = 5833;
    public static final int CMD_HELIOBUS_SNS_READ_SC_RSP = 5842;
    public static final int CMD_HELIOBUS_UPGRADE_LEVEL_CS_REQ = 5843;
    public static final int CMD_HELIOBUS_START_RAID_CS_REQ = 5845;
    public static final int CMD_HELIOBUS_ENTER_BATTLE_CS_REQ = 5853;
    public static final int CMD_HELIOBUS_ACTIVITY_DATA_SC_RSP = 5854;
    public static final int CMD_HELIOBUS_ENTER_BATTLE_SC_RSP = 5856;
    public static final int CMD_HELIOBUS_CHALLENGE_UPDATE_NOTIFY = 5865;
    public static final int CMD_HELIOBUS_SNS_POST_CS_REQ = 5873;
    public static final int CMD_HELIOBUS_SNS_COMMENT_SC_RSP = 5878;
    public static final int CMD_HELIOBUS_INFO_CHANGED_NOTIFY = 5881;
    public static final int CMD_HELIOBUS_ACTIVITY_DATA_CS_REQ = 5883;
    public static final int CMD_HELIOBUS_START_RAID_SC_RSP = 5885;
    public static final int CMD_HELIOBUS_SELECT_SKILL_SC_RSP = 5888;
    public static final int CMD_HELIOBUS_SNS_LIKE_SC_RSP = 5891;
    public static final int CMD_HELIOBUS_SNS_READ_CS_REQ = 5896;

    // ---- Museum CmdIDs ----
    public static final int CMD_UPGRADE_AREA_STAT_SC_RSP = 4304;
    public static final int CMD_REMOVE_STUFF_FROM_AREA_CS_REQ = 4307;
    public static final int CMD_FINISH_CUR_TURN_CS_REQ = 4308;
    public static final int CMD_UPGRADE_AREA_SC_RSP = 4312;
    public static final int CMD_SET_STUFF_TO_AREA_SC_RSP = 4333;
    public static final int CMD_TAKE_COLLECT_REWARD_CS_REQ = 4336;
    public static final int CMD_BUY_NPC_STUFF_SC_RSP = 4342;
    public static final int CMD_UPGRADE_AREA_CS_REQ = 4343;
    public static final int CMD_MUSEUM_RANDOM_EVENT_SELECT_CS_REQ = 4345;
    public static final int CMD_MUSEUM_RANDOM_EVENT_QUERY_CS_REQ = 4353;
    public static final int CMD_GET_MUSEUM_INFO_SC_RSP = 4354;
    public static final int CMD_MUSEUM_RANDOM_EVENT_QUERY_SC_RSP = 4356;
    public static final int CMD_UPGRADE_AREA_STAT_CS_REQ = 4369;
    public static final int CMD_SET_STUFF_TO_AREA_CS_REQ = 4373;
    public static final int CMD_TAKE_COLLECT_REWARD_SC_RSP = 4379;
    public static final int CMD_FINISH_CUR_TURN_SC_RSP = 4381;
    public static final int CMD_GET_MUSEUM_INFO_CS_REQ = 4383;
    public static final int CMD_MUSEUM_RANDOM_EVENT_SELECT_SC_RSP = 4385;
    public static final int CMD_SYNC_MUSEUM_INFO_CHANGED_NOTIFY = 4388;
    public static final int CMD_REMOVE_STUFF_FROM_AREA_SC_RSP = 4391;
    public static final int CMD_BUY_NPC_STUFF_CS_REQ = 4396;
    public static final int CMD_SYNC_MUSEUM_FUNDS_CHANGED_NOTIFY = 4400;

    // ---- AetherDivide CmdIDs ----
    public static final int CMD_ENTER_AETHER_SCENE_SC_RSP = 4801;
    public static final int CMD_AETHER_TAKE_CHALLENGE_REWARD_CS_REQ = 4802;
    public static final int CMD_START_AETHER_STAGE_BATTLE_CS_REQ = 4806;
    public static final int CMD_START_AETHER_SCENE_BATTLE_CS_REQ = 4807;
    public static final int CMD_SET_AETHER_LINEUP_CS_REQ = 4809;
    public static final int CMD_GET_AETHER_CHALLENGE_INFO_SC_RSP = 4810;
    public static final int CMD_LEAVE_AETHER_SCENE_CS_REQ = 4811;
    public static final int CMD_START_AETHER_CHALLENGE_BATTLE_CS_REQ = 4813;
    public static final int CMD_START_AETHER_SCENE_BATTLE_SC_RSP = 4815;
    public static final int CMD_ENTER_AETHER_SCENE_CS_REQ = 4816;
    public static final int CMD_START_AETHER_STAGE_BATTLE_SC_RSP = 4821;
    public static final int CMD_EQUIP_AETHER_PASSIVE_CS_REQ = 4823;
    public static final int CMD_START_AETHER_CHALLENGE_BATTLE_SC_RSP = 4827;
    public static final int CMD_CLEAR_AETHER_PASSIVE_SC_RSP = 4828;
    public static final int CMD_GET_AETHER_INFO_SC_RSP = 4830;
    public static final int CMD_SWITCH_AETHER_LINEUP_SLOT_SC_RSP = 4832;
    public static final int CMD_GET_AETHER_CHALLENGE_INFO_CS_REQ = 4833;
    public static final int CMD_GET_AETHER_INFO_CS_REQ = 4836;
    public static final int CMD_AETHER_TAKE_CHALLENGE_REWARD_SC_RSP = 4837;
    public static final int CMD_AETHER_REFRESH_ENDLESS_SC_RSP = 4839;
    public static final int CMD_AETHER_SPIRIT_EXP_UP_CS_REQ = 4840;
    public static final int CMD_EQUIP_AETHER_PASSIVE_SC_RSP = 4841;
    public static final int CMD_CLEAR_AETHER_PASSIVE_CS_REQ = 4842;
    public static final int CMD_SET_AETHER_LINEUP_SC_RSP = 4843;
    public static final int CMD_LEAVE_AETHER_SCENE_SC_RSP = 4844;
    public static final int CMD_AETHER_SPIRIT_EXP_UP_SC_RSP = 4845;
    public static final int CMD_SWITCH_AETHER_LINEUP_SLOT_CS_REQ = 4847;
    public static final int CMD_AETHER_REFRESH_ENDLESS_CS_REQ = 4850;

    private NativeMemoir4752() {}

    @FunctionalInterface
    private interface Body { void write(ProtoSink out) throws IOException; }

    private static byte[] encode(Body body) {
        var baos = new ByteArrayOutputStream();
        try { body.write(ProtoSink.newInstance(baos)); }
        catch (IOException e) { throw new IllegalStateException("Failed to encode NativeMemoir4752", e); }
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

    private static byte[] readLengthDelimited(ProtoSource in) throws IOException {
        int len = in.readLength();
        byte[] buf = new byte[len];
        for (int i = 0; i < len; i++) {
            buf[i] = in.readRawByte();
        }
        return buf;
    }

    private static void readPackedOrSingleUInt32(ProtoSource in, int wireType, List<Integer> dst) throws IOException {
        if (wireType == 0) {
            dst.add(in.readUInt32());
        } else if (wireType == 2) {
            int len = in.readLength();
            int lim = in.pushLimit(len);
            while (!in.isAtEnd()) dst.add(in.readUInt32());
            in.popLimit(lim);
        }
    }

    // ==================== 1. DrinkMaker Parsers & Encoders ====================

    public static DrinkData parseDrinkData(byte[] bytes) throws IOException {
        DrinkData d = new DrinkData();
        if (bytes == null || bytes.length == 0) return d;
        var in = ProtoSource.newInstance(bytes);
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 1) readPackedOrSingleUInt32(in, wt, d.ingredients);
            else if (f == 2 && wt == 0) d.ice = in.readUInt32();
            else if (f == 5 && wt == 0) d.cup = in.readUInt32();
            else if (f == 11 && wt == 0) d.decoration = in.readUInt32();
            else if (f == 15 && wt == 0) d.formulaId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return d;
    }

    private static byte[] encodeDrinkData(DrinkData d) {
        return encode(out -> {
            if (d == null) return;
            if (d.ingredients != null) {
                for (int ing : d.ingredients) out.writeUInt32(1, ing);
            }
            if (d.ice > 0) out.writeUInt32(2, d.ice);
            if (d.cup > 0) out.writeUInt32(5, d.cup);
            if (d.decoration > 0) out.writeUInt32(11, d.decoration);
            if (d.formulaId > 0) out.writeUInt32(15, d.formulaId);
        });
    }

    private static byte[] encodeDrinkGuest(DrinkGuestState g) {
        return encode(out -> {
            if (g == null) return;
            if (g.guestId > 0) out.writeUInt32(6, g.guestId);
            if (g.faith > 0) out.writeUInt32(8, g.faith);
            if (g.unlockedDrinks != null) {
                for (int d : g.unlockedDrinks) out.writeUInt32(10, d);
            }
        });
    }

    private static byte[] encodeCheersGuest(DrinkCheersRecord r) {
        return encode(out -> {
            if (r == null) return;
            if (r.drink != null) child(out, 2, encodeDrinkData(r.drink));
            if (r.guestId > 0) out.writeUInt32(12, r.guestId);
            if (r.commentIds != null) {
                for (int c : r.commentIds) out.writeUInt32(13, c);
            }
            if (r.finished) out.writeBool(14, true);
        });
    }

    public record MakeDrinkReq(int guestSequenceId, DrinkData drink) {}
    public static MakeDrinkReq parseMakeDrinkReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int seq = 0; DrinkData drink = new DrinkData();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 8 && wt == 0) seq = in.readUInt32();
            else if (f == 11 && wt == 2) drink = parseDrinkData(readLengthDelimited(in));
            else if (!in.skipField(tag)) break;
        }
        return new MakeDrinkReq(seq, drink);
    }

    public record MakeMissionDrinkReq(boolean isSave, DrinkData drink, int missionId) {}
    public static MakeMissionDrinkReq parseMakeMissionDrinkReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        boolean isSave = false; DrinkData drink = new DrinkData(); int missionId = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 2 && wt == 0) isSave = in.readBool();
            else if (f == 12 && wt == 2) drink = parseDrinkData(readLengthDelimited(in));
            else if (f == 13 && wt == 0) missionId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new MakeMissionDrinkReq(isSave, drink, missionId);
    }

    public record DrinkChallengeReq(int challengeId, DrinkData drink) {}
    public static DrinkChallengeReq parseDrinkChallengeReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int cid = 0; DrinkData drink = new DrinkData();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 7 && wt == 2) drink = parseDrinkData(readLengthDelimited(in));
            else if (f == 8 && wt == 0) cid = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new DrinkChallengeReq(cid, drink);
    }

    public record CheersMakeDrinkReq(DrinkData drink, int guestId, int groupId, boolean isSucc) {}
    public static CheersMakeDrinkReq parseCheersMakeDrinkReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        DrinkData drink = new DrinkData(); int guestId = 0, groupId = 0; boolean isSucc = false;
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 3 && wt == 2) drink = parseDrinkData(readLengthDelimited(in));
            else if (f == 4 && wt == 0) guestId = in.readUInt32();
            else if (f == 8 && wt == 0) groupId = in.readUInt32();
            else if (f == 13 && wt == 0) isSucc = in.readBool();
            else if (!in.skipField(tag)) break;
        }
        return new CheersMakeDrinkReq(drink, guestId, groupId, isSucc);
    }

    /** GetDrinkMakerDataScRsp (6999): 2=exp, 3=lastDrink, 4=level, 6=retcode, 8=tips, 9=guests, 10=formulas, 13=day, 14=curPhase, 15=nextSeqId */
    public static byte[] encodeGetDrinkMakerDataRsp(int retcode, DrinkMakerState st) {
        return encode(out -> {
            if (st.exp > 0) out.writeUInt32(2, st.exp);
            if (st.lastDrink != null) child(out, 3, encodeDrinkData(st.lastDrink));
            if (st.level > 0) out.writeUInt32(4, st.level);
            if (retcode != 0) out.writeUInt32(6, retcode);
            if (st.tips > 0) out.writeUInt32(8, st.tips);
            for (DrinkGuestState g : st.guests.values()) child(out, 9, encodeDrinkGuest(g));
            for (int f : st.unlockedFormulas) out.writeUInt32(10, f);
            if (st.day > 0) out.writeUInt32(13, st.day);
            if (st.curPhase > 0) out.writeUInt32(14, st.curPhase);
            if (st.nextSequenceId > 0) out.writeUInt32(15, st.nextSequenceId);
        });
    }

    /** MakeDrinkScRsp (6992): 1=nextSeqId, 3=isSucc, 8=retcode */
    public static byte[] encodeMakeDrinkRsp(int retcode, int nextSeqId, boolean isSucc) {
        return encode(out -> {
            if (nextSeqId > 0) out.writeUInt32(1, nextSeqId);
            if (isSucc) out.writeBool(3, true);
            if (retcode != 0) out.writeUInt32(8, retcode);
        });
    }

    /** MakeMissionDrinkScRsp (6996): 7=retcode, 10=isSucc, 11=isSave, 14=drink */
    public static byte[] encodeMakeMissionDrinkRsp(int retcode, boolean isSucc, boolean isSave, DrinkData drink) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(7, retcode);
            if (isSucc) out.writeBool(10, true);
            if (isSave) out.writeBool(11, true);
            if (drink != null) child(out, 14, encodeDrinkData(drink));
        });
    }

    /** EndDrinkMakerSequenceScRsp (6995): 2=reward, 3=reqResults, 4=level, 6=tips, 7=retcode, 9=nextSeqId, 10=guest, 14=exp */
    public static byte[] encodeEndDrinkSequenceRsp(int retcode, DrinkMakerState st, DrinkGuestState guest, List<GameItem> rewards) {
        return encode(out -> {
            NativeItemList4752.writeField(out, 2, rewards);
            child(out, 3, encode(r -> {
                r.writeUInt32(11, 1);
                r.writeBool(12, true);
            }));
            if (st.level > 0) out.writeUInt32(4, st.level);
            if (st.tips > 0) out.writeUInt32(6, st.tips);
            if (retcode != 0) out.writeUInt32(7, retcode);
            if (st.nextSequenceId > 0) out.writeUInt32(9, st.nextSequenceId);
            if (guest != null) child(out, 10, encodeDrinkGuest(guest));
            if (st.exp > 0) out.writeUInt32(14, st.exp);
        });
    }

    /** DrinkMakerChallengeScRsp (6988): 4=challengeId, 6=isSucc, 9=reward, 10=retcode */
    public static byte[] encodeDrinkChallengeRsp(int retcode, int challengeId, boolean isSucc, List<GameItem> rewards) {
        return encode(out -> {
            if (challengeId > 0) out.writeUInt32(4, challengeId);
            if (isSucc) out.writeBool(6, true);
            NativeItemList4752.writeField(out, 9, rewards);
            if (retcode != 0) out.writeUInt32(10, retcode);
        });
    }

    /** DrinkMakerCheersGetDataScRsp (6982): 2=curGroupId, 6=retcode, 7=cheersGuests, 12=finishNum */
    public static byte[] encodeCheersGetDataRsp(int retcode, DrinkMakerState st) {
        return encode(out -> {
            if (st.cheersGroupId > 0) out.writeUInt32(2, st.cheersGroupId);
            if (retcode != 0) out.writeUInt32(6, retcode);
            for (DrinkCheersRecord rec : st.cheersRecords.values()) child(out, 7, encodeCheersGuest(rec));
            if (st.cheersFinishNum > 0) out.writeUInt32(12, st.cheersFinishNum);
        });
    }

    /** DrinkMakerCheersMakeDrinkScRsp (6987): 1=retcode, 15=cheersGuest */
    public static byte[] encodeCheersMakeDrinkRsp(int retcode, DrinkCheersRecord rec) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            if (rec != null) child(out, 15, encodeCheersGuest(rec));
        });
    }

    /** DrinkMakerCheersEnterNextGroupScRsp (7000): 7=retcode, 8=curGroupId */
    public static byte[] encodeCheersNextGroupRsp(int retcode, int curGroupId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(7, retcode);
            if (curGroupId > 0) out.writeUInt32(8, curGroupId);
        });
    }

    /** DrinkMakerUpdateTipsNotify (6983): 11=tips */
    public static byte[] encodeDrinkTipsNotify(int tips) {
        return encode(out -> { if (tips > 0) out.writeUInt32(11, tips); });
    }

    // ==================== 2. Heliobus Parsers & Encoders ====================

    private static byte[] encodeHeliobusPost(HeliobusPostState p) {
        return encode(out -> {
            if (p == null) return;
            if (p.contentId > 0) out.writeUInt32(1, p.contentId);
            if (p.titleId > 0) out.writeUInt32(4, p.titleId);
            if (p.likes > 0) out.writeUInt32(5, p.likes);
            for (int cid : p.commentIds) {
                child(out, 6, encode(c -> c.writeUInt32(1, cid)));
            }
            if (p.extra > 0) out.writeUInt32(8, p.extra);
            if (p.postId > 0) out.writeUInt32(10, p.postId);
            if (p.isRead) out.writeBool(11, true);
            if (p.isLiked) out.writeBool(15, true);
        });
    }

    public static int parseSingleUInt32(byte[] data, int expectedField) throws IOException {
        var in = ProtoSource.newInstance(data);
        int val = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if ((tag >>> 3) == expectedField && (tag & 7) == 0) val = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return val;
    }

    public record HeliobusPostReq(int postId, int titleId, int contentId) {}
    public static HeliobusPostReq parseHeliobusPostReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int postId = 0, titleId = 0, contentId = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 2 && wt == 0) titleId = in.readUInt32();
            else if (f == 6 && wt == 0) contentId = in.readUInt32();
            else if (f == 13 && wt == 0) postId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new HeliobusPostReq(postId, titleId, contentId);
    }

    public record HeliobusCommentReq(int postId, int commentId, int replyId) {}
    public static HeliobusCommentReq parseHeliobusCommentReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int postId = 0, commentId = 0, replyId = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 10 && wt == 0) commentId = in.readUInt32();
            else if (f == 12 && wt == 0) postId = in.readUInt32();
            else if (f == 15 && wt == 0) replyId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new HeliobusCommentReq(postId, commentId, replyId);
    }

    public record HeliobusEnterBattleReq(int eventId, int skillId, List<Integer> avatarIds) {}
    public static HeliobusEnterBattleReq parseHeliobusEnterBattleReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int eventId = 0, skillId = 0; List<Integer> avatars = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 13 && wt == 0) skillId = in.readUInt32();
            else if (f == 14) readPackedOrSingleUInt32(in, wt, avatars);
            else if (f == 15 && wt == 0) eventId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new HeliobusEnterBattleReq(eventId, skillId, avatars);
    }

    public record HeliobusStartRaidReq(int propId, int raidId, int skillId, boolean isSave, int challengeId, List<Integer> avatarIds) {}
    public static HeliobusStartRaidReq parseHeliobusStartRaidReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int propId = 0, raidId = 0, skillId = 0, challengeId = 0; boolean isSave = false;
        List<Integer> avatars = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 1 && wt == 0) propId = in.readUInt32();
            else if (f == 4 && wt == 0) raidId = in.readUInt32();
            else if (f == 8 && wt == 0) skillId = in.readUInt32();
            else if (f == 10 && wt == 0) isSave = in.readBool();
            else if (f == 12 && wt == 0) challengeId = in.readUInt32();
            else if (f == 13) readPackedOrSingleUInt32(in, wt, avatars);
            else if (!in.skipField(tag)) break;
        }
        return new HeliobusStartRaidReq(propId, raidId, skillId, isSave, challengeId, avatars);
    }

    /** HeliobusActivityDataScRsp (5854): 2=income, 3=phase, 5=level, 6=posts, 7=curChallenge, 10=retcode, 11=skillInfo, 12=challenges, 13=lineups, 15=fans */
    public static byte[] encodeHeliobusDataRsp(int retcode, HeliobusState st) {
        return encode(out -> {
            if (st.income > 0) out.writeUInt32(2, st.income);
            if (st.phase > 0) out.writeUInt32(3, st.phase);
            if (st.level > 0) out.writeUInt32(5, st.level);
            for (HeliobusPostState p : st.posts.values()) child(out, 6, encodeHeliobusPost(p));
            if (st.curChallengeId > 0) out.writeUInt32(7, st.curChallengeId);
            if (retcode != 0) out.writeUInt32(10, retcode);
            child(out, 11, encode(sk -> {
                for (int sid : st.unlockedSkills) sk.writeUInt32(8, sid);
                if (st.selectedSkillId > 0) sk.writeUInt32(15, st.selectedSkillId);
            }));
            for (HeliobusChallengeState ch : st.challenges.values()) {
                child(out, 12, encode(c -> {
                    if (ch.challengeId > 0) c.writeUInt32(1, ch.challengeId);
                    if (ch.finished) c.writeBool(9, true);
                    if (ch.stars > 0) c.writeUInt32(11, ch.stars);
                }));
            }
            for (HeliobusLineupState lu : st.lineups.values()) {
                child(out, 13, encode(l -> {
                    if (lu.skillId > 0) l.writeUInt32(1, lu.skillId);
                    for (int aid : lu.avatarIds) l.writeUInt32(4, aid);
                    if (lu.groupId > 0) l.writeUInt32(7, lu.groupId);
                }));
            }
            if (st.fans > 0) out.writeUInt32(15, st.fans);
        });
    }

    /** HeliobusSnsReadScRsp (5842): 6=retcode, 14=postId */
    public static byte[] encodeHeliobusSnsReadRsp(int retcode, int postId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(6, retcode);
            if (postId > 0) out.writeUInt32(14, postId);
        });
    }

    /** HeliobusSnsPostScRsp (5833): 4=post, 14=retcode */
    public static byte[] encodeHeliobusSnsPostRsp(int retcode, HeliobusPostState post) {
        return encode(out -> {
            if (post != null) child(out, 4, encodeHeliobusPost(post));
            if (retcode != 0) out.writeUInt32(14, retcode);
        });
    }

    /** HeliobusSnsLikeScRsp (5891): 7=postId, 10=retcode, 14=isLiked */
    public static byte[] encodeHeliobusSnsLikeRsp(int retcode, int postId, boolean isLiked) {
        return encode(out -> {
            if (postId > 0) out.writeUInt32(7, postId);
            if (retcode != 0) out.writeUInt32(10, retcode);
            if (isLiked) out.writeBool(14, true);
        });
    }

    /** HeliobusSnsCommentScRsp (5878): 1=retcode, 14=post */
    public static byte[] encodeHeliobusSnsCommentRsp(int retcode, HeliobusPostState post) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            if (post != null) child(out, 14, encodeHeliobusPost(post));
        });
    }

    /** HeliobusUpgradeLevelScRsp (5812): 8=retcode, 13=level */
    public static byte[] encodeHeliobusUpgradeLevelRsp(int retcode, int level) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(8, retcode);
            if (level > 0) out.writeUInt32(13, level);
        });
    }

    /** HeliobusSelectSkillScRsp (5888): 7=retcode, 10=skillId */
    public static byte[] encodeHeliobusSelectSkillRsp(int retcode, int skillId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(7, retcode);
            if (skillId > 0) out.writeUInt32(10, skillId);
        });
    }

    /** HeliobusEnterBattleScRsp (5856): 6=battleInfo, 8=eventId, 11=retcode */
    public static byte[] encodeHeliobusEnterBattleRsp(int retcode, int eventId, Battle battle) {
        return encode(out -> {
            if (battle != null) out.writeMessage(6, battle.toProto());
            if (eventId > 0) out.writeUInt32(8, eventId);
            if (retcode != 0) out.writeUInt32(11, retcode);
        });
    }

    /** HeliobusStartRaidScRsp (5885): 6=retcode, 7=GEGLJDELBHA(2=challengeId, 11=worldLevel) */
    public static byte[] encodeHeliobusStartRaidRsp(int retcode, int challengeId, int worldLevel) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(6, retcode);
            if (challengeId > 0) {
                child(out, 7, encode(r -> {
                    r.writeUInt32(2, challengeId);
                    if (worldLevel > 0) r.writeUInt32(11, worldLevel);
                }));
            }
        });
    }

    /** HeliobusInfoChangedScNotify (5881): 2=phase, 3=fans, 10=income, 14=posts */
    public static byte[] encodeHeliobusInfoChangedNotify(HeliobusState st, Collection<HeliobusPostState> updatedPosts) {
        return encode(out -> {
            if (st.phase > 0) out.writeUInt32(2, st.phase);
            if (st.fans > 0) out.writeUInt32(3, st.fans);
            if (st.income > 0) out.writeUInt32(10, st.income);
            if (updatedPosts != null) {
                for (HeliobusPostState p : updatedPosts) child(out, 14, encodeHeliobusPost(p));
            }
        });
    }

    // ==================== 3. Museum Parsers & Encoders ====================

    private static byte[] encodeMuseumArea(MuseumAreaState a) {
        return encode(out -> {
            if (a.statB > 0) out.writeUInt32(1, a.statB);
            for (var entry : a.staffSlots.entrySet()) {
                int pos = entry.getKey();
                int staffId = entry.getValue();
                if (staffId > 0) {
                    child(out, 6, encode(s -> {
                        s.writeUInt32(4, staffId);
                        if (pos > 0) s.writeUInt32(11, pos);
                    }));
                }
            }
            if (a.level > 0) out.writeUInt32(7, a.level);
            if (a.statC > 0) out.writeUInt32(8, a.statC);
            if (a.areaId > 0) out.writeUInt32(10, a.areaId);
            if (a.statA > 0) out.writeUInt32(15, a.statA);
        });
    }

    private static byte[] encodeMuseumTarget(MuseumState st) {
        return encode(out -> {
            if (st.exp > 0) out.writeUInt32(4, st.exp);
            if (st.level > 0) out.writeUInt32(7, st.level);
            if (st.targetId > 0) out.writeUInt32(13, st.targetId);
        });
    }

    private static byte[] encodeMuseumRandomEvents(MuseumState st) {
        return encode(out -> {
            for (int cid : st.completedRandomEvents) out.writeUInt32(4, cid);
            for (var entry : st.randomEventChoices.entrySet()) {
                int eid = entry.getKey();
                int choice = entry.getValue();
                child(out, 9, encode(ev -> {
                    ev.writeUInt32(5, choice > 0 ? 3 : 1);
                    if (choice > 0) ev.writeUInt32(9, choice);
                    ev.writeUInt32(11, eid);
                }));
            }
            if (st.curTurn > 0) out.writeUInt32(11, st.curTurn);
        });
    }

    private static int findStaffArea(MuseumState st, int staffId) {
        for (MuseumAreaState a : st.areas.values()) {
            if (a.staffSlots.containsValue(staffId)) return a.areaId;
        }
        return 0;
    }

    /** GetMuseumInfoScRsp (4354) */
    public static byte[] encodeGetMuseumInfoRsp(int retcode, MuseumState st) {
        return encode(out -> {
            if (st.curTurn > 0) out.writeUInt32(1, st.curTurn);
            if (st.lastTurnFundGain > 0) out.writeUInt32(2, st.lastTurnFundGain);
            for (MuseumAreaState a : st.areas.values()) child(out, 3, encodeMuseumArea(a));
            if (st.exp > 0) out.writeUInt32(4, st.exp);
            if (st.level > 0) out.writeUInt32(5, st.level);
            child(out, 7, encodeMuseumTarget(st));
            for (int ex : st.ownedExhibitIds) out.writeUInt32(8, ex);
            if (st.totalTurns > 0) out.writeUInt32(9, st.totalTurns);
            for (int c : st.claimedCollectRewards) out.writeUInt32(10, c);
            for (int sid : st.ownedStaffIds) {
                int assignedArea = findStaffArea(st, sid);
                child(out, 11, encode(sf -> {
                    sf.writeUInt32(6, sid);
                    if (assignedArea > 0) sf.writeUInt32(10, assignedArea);
                }));
            }
            if (st.exp > 0) out.writeUInt32(12, st.exp);
            if (retcode != 0) out.writeUInt32(13, retcode);
            child(out, 14, encodeMuseumRandomEvents(st));
            if (st.funds > 0) out.writeUInt32(15, st.funds);
        });
    }

    /** SyncMuseumInfoChangedScNotify (4388) */
    public static byte[] encodeSyncMuseumInfoChangedNotify(MuseumState st) {
        return encode(out -> {
            if (st.curTurn > 0) out.writeUInt32(1, st.curTurn);
            if (st.exp > 0) out.writeUInt32(2, st.exp);
            for (int c : st.claimedCollectRewards) out.writeUInt32(3, c);
            for (int sid : st.ownedStaffIds) {
                int assignedArea = findStaffArea(st, sid);
                child(out, 4, encode(sf -> {
                    sf.writeUInt32(6, sid);
                    if (assignedArea > 0) sf.writeUInt32(10, assignedArea);
                }));
            }
            if (st.totalTurns > 0) out.writeUInt32(5, st.totalTurns);
            if (st.exp > 0) out.writeUInt32(7, st.exp);
            for (int ex : st.ownedExhibitIds) out.writeUInt32(8, ex);
            if (st.lastTurnFundGain > 0) out.writeUInt32(9, st.lastTurnFundGain);
            for (MuseumAreaState a : st.areas.values()) child(out, 11, encodeMuseumArea(a));
            if (st.level > 0) out.writeUInt32(12, st.level);
            child(out, 13, encodeMuseumTarget(st));
            if (st.funds > 0) out.writeUInt32(14, st.funds);
            child(out, 15, encodeMuseumRandomEvents(st));
        });
    }

    /** SyncMuseumFundsChangedScNotify (4400): 8=funds */
    public static byte[] encodeSyncMuseumFundsNotify(int funds) {
        return encode(out -> { if (funds > 0) out.writeUInt32(8, funds); });
    }

    public record SetStuffReq(int areaId, int staffId, int pos) {}
    public static SetStuffReq parseSetStuffReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int areaId = 0, staffId = 0, pos = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 2 && wt == 0) areaId = in.readUInt32();
            else if (f == 12 && wt == 0) staffId = in.readUInt32();
            else if (f == 14 && wt == 0) pos = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new SetStuffReq(areaId, staffId, pos);
    }

    public record UpgradeAreaReq(int areaId, int level) {}
    public static UpgradeAreaReq parseUpgradeAreaReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int areaId = 0, level = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 6 && wt == 0) areaId = in.readUInt32();
            else if (f == 10 && wt == 0) level = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new UpgradeAreaReq(areaId, level);
    }

    public record UpgradeAreaStatReq(int level, int areaId, int statType) {}
    public static UpgradeAreaStatReq parseUpgradeAreaStatReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int level = 0, areaId = 0, statType = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 3 && wt == 0) level = in.readUInt32();
            else if (f == 6 && wt == 0) areaId = in.readUInt32();
            else if (f == 12 && wt == 0) statType = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new UpgradeAreaStatReq(level, areaId, statType);
    }

    public record MuseumRandomSelectReq(int choiceId, int eventId) {}
    public static MuseumRandomSelectReq parseMuseumRandomSelectReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int choiceId = 0, eventId = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 4 && wt == 0) choiceId = in.readUInt32();
            else if (f == 8 && wt == 0) eventId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new MuseumRandomSelectReq(choiceId, eventId);
    }

    /** BuyNpcStuffScRsp (4342): 4=retcode, 14=staffId */
    public static byte[] encodeBuyNpcStuffRsp(int retcode, int staffId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(4, retcode);
            if (staffId > 0) out.writeUInt32(14, staffId);
        });
    }

    /** SetStuffToAreaScRsp (4333): 2=pos, 7=areaId, 9=staffId, 15=retcode */
    public static byte[] encodeSetStuffToAreaRsp(int retcode, int pos, int areaId, int staffId) {
        return encode(out -> {
            if (pos > 0) out.writeUInt32(2, pos);
            if (areaId > 0) out.writeUInt32(7, areaId);
            if (staffId > 0) out.writeUInt32(9, staffId);
            if (retcode != 0) out.writeUInt32(15, retcode);
        });
    }

    /** RemoveStuffFromAreaScRsp (4391): 3=staffId, 12=retcode */
    public static byte[] encodeRemoveStuffRsp(int retcode, int staffId) {
        return encode(out -> {
            if (staffId > 0) out.writeUInt32(3, staffId);
            if (retcode != 0) out.writeUInt32(12, retcode);
        });
    }

    /** UpgradeAreaScRsp (4312): 4=areaId, 5=retcode, 10=level */
    public static byte[] encodeUpgradeAreaRsp(int retcode, int areaId, int level) {
        return encode(out -> {
            if (areaId > 0) out.writeUInt32(4, areaId);
            if (retcode != 0) out.writeUInt32(5, retcode);
            if (level > 0) out.writeUInt32(10, level);
        });
    }

    /** UpgradeAreaStatScRsp (4304): 3=statType, 4=level, 6=retcode, 13=areaId */
    public static byte[] encodeUpgradeAreaStatRsp(int retcode, int statType, int level, int areaId) {
        return encode(out -> {
            if (statType > 0) out.writeUInt32(3, statType);
            if (level > 0) out.writeUInt32(4, level);
            if (retcode != 0) out.writeUInt32(6, retcode);
            if (areaId > 0) out.writeUInt32(13, areaId);
        });
    }

    /** FinishCurTurnScRsp (4381): 6=retcode */
    public static byte[] encodeFinishCurTurnRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(6, retcode); });
    }

    /** TakeCollectRewardRsp (4379): 1=itemId, 7=reward(ItemList), 10=retcode */
    public static byte[] encodeTakeCollectRewardRsp(int retcode, int itemId, List<GameItem> rewards) {
        return encode(out -> {
            if (itemId > 0) out.writeUInt32(1, itemId);
            NativeItemList4752.writeField(out, 7, rewards);
            if (retcode != 0) out.writeUInt32(10, retcode);
        });
    }

    /** MuseumRandomEventQueryScRsp (4356): 1=info, 3=retcode */
    public static byte[] encodeMuseumRandomEventQueryRsp(int retcode, MuseumState st) {
        return encode(out -> {
            child(out, 1, encodeMuseumRandomEvents(st));
            if (retcode != 0) out.writeUInt32(3, retcode);
        });
    }

    /** MuseumRandomEventSelectScRsp (4385): 4=eventId, 7=choiceId, 11=retcode */
    public static byte[] encodeMuseumRandomEventSelectRsp(int retcode, int eventId, int choiceId) {
        return encode(out -> {
            if (eventId > 0) out.writeUInt32(4, eventId);
            if (choiceId > 0) out.writeUInt32(7, choiceId);
            if (retcode != 0) out.writeUInt32(11, retcode);
        });
    }

    // ==================== 4. AetherDivide Parsers & Encoders ====================

    private static byte[] encodeAetherLineup(int slot, List<Integer> spiritIds) {
        return encode(out -> {
            if (spiritIds != null) {
                for (int sid : spiritIds) out.writeUInt32(1, sid);
            }
            if (slot > 0) out.writeUInt32(5, slot);
        });
    }

    private static byte[] encodeAetherSkillItem(int itemId, int num, int used) {
        return encode(out -> {
            if (used > 0) out.writeUInt32(1, used);
            if (itemId > 0) out.writeUInt32(2, itemId);
            if (num > 0) out.writeUInt32(3, num);
        });
    }

    private static byte[] encodeAetherSpirit(AetherSpiritState sp) {
        return encode(out -> {
            if (sp == null) return;
            if (sp.exp > 0) out.writeUInt32(1, sp.exp);
            if (sp.promotion > 0) out.writeUInt32(2, sp.promotion);
            for (var entry : sp.passiveSlots.entrySet()) {
                int slot = entry.getKey();
                int itemId = entry.getValue();
                if (itemId > 0) {
                    child(out, 9, encode(p -> {
                        p.writeUInt32(1, itemId);
                        if (slot > 0) p.writeUInt32(9, slot);
                    }));
                }
            }
            if (sp.spiritId > 0) out.writeUInt32(13, sp.spiritId);
            child(out, 15, encode(bar -> {
                if (sp.spCur > 0) bar.writeUInt32(1, sp.spCur);
                if (sp.spMax > 0) bar.writeUInt32(2, sp.spMax);
            }));
        });
    }

    private static byte[] encodeAetherBattleInfo(int battleId, int stageId, int seed, List<AetherSpiritState> team) {
        return encode(out -> {
            int idx = 0;
            for (AetherSpiritState sp : team) {
                final int index = idx++;
                child(out, 3, encode(av -> {
                    av.writeUInt32(1, sp.spiritId);
                    if (index > 0) av.writeUInt32(2, index);
                    av.writeUInt32(3, Math.max(1, sp.promotion));
                    for (int itemId : sp.passiveSlots.values()) {
                        if (itemId > 0) av.writeUInt32(4, itemId);
                    }
                    av.writeUInt32(5, 1);
                    child(av, 6, encode(bar -> {
                        bar.writeUInt32(1, Math.max(0, sp.spCur));
                        bar.writeUInt32(2, Math.max(1, sp.spMax));
                    }));
                }));
            }
            if (battleId > 0) out.writeUInt32(5, battleId);
            if (stageId > 0) out.writeUInt32(9, stageId);
            if (seed > 0) out.writeUInt32(12, seed);
        });
    }

    public record SetAetherLineupReq(int slot, List<Integer> spiritIds) {}
    public static SetAetherLineupReq parseSetAetherLineupReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int slot = 0; List<Integer> spirits = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            if ((tag >>> 3) == 14 && (tag & 7) == 2) {
                byte[] child = readLengthDelimited(in);
                var ci = ProtoSource.newInstance(child);
                for (int ct; (ct = ci.readTag()) != 0;) {
                    int cf = ct >>> 3, cwt = ct & 7;
                    if (cf == 1) readPackedOrSingleUInt32(ci, cwt, spirits);
                    else if (cf == 5 && cwt == 0) slot = ci.readUInt32();
                    else if (!ci.skipField(ct)) break;
                }
            } else if (!in.skipField(tag)) break;
        }
        return new SetAetherLineupReq(slot, spirits);
    }

    public record AetherExpUpReq(int spiritId, int expItemCount, int extraCount) {}
    public static AetherExpUpReq parseAetherExpUpReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int spiritId = 0, expCount = 0, extra = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 7 && wt == 0) expCount = in.readUInt32();
            else if (f == 14 && wt == 0) spiritId = in.readUInt32();
            else if (f == 15 && wt == 0) extra = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new AetherExpUpReq(spiritId, expCount, extra);
    }

    public record EquipAetherPassiveReq(int spiritId, int itemId, int slot) {}
    public static EquipAetherPassiveReq parseEquipAetherPassiveReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int spiritId = 0, itemId = 0, slot = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 1 && wt == 0) spiritId = in.readUInt32();
            else if (f == 2 && wt == 0) itemId = in.readUInt32();
            else if (f == 14 && wt == 0) slot = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new EquipAetherPassiveReq(spiritId, itemId, slot);
    }

    public record ClearAetherPassiveReq(int spiritId, int slot) {}
    public static ClearAetherPassiveReq parseClearAetherPassiveReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int spiritId = 0, slot = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 6 && wt == 0) spiritId = in.readUInt32();
            else if (f == 12 && wt == 0) slot = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new ClearAetherPassiveReq(spiritId, slot);
    }

    public record StartAetherChallengeReq(int challengeId, int lineupSlot) {}
    public static StartAetherChallengeReq parseStartAetherChallengeReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int cid = 0, slot = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 6 && wt == 0) cid = in.readUInt32();
            else if (f == 10 && wt == 0) slot = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new StartAetherChallengeReq(cid, slot);
    }

    public record StartAetherSceneBattleReq(int castEntityId, int eventId, int castEntityId2) {}
    public static StartAetherSceneBattleReq parseStartAetherSceneBattleReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int c1 = 0, ev = 0, c2 = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 1 && wt == 0) c1 = in.readUInt32();
            else if (f == 8 && wt == 0) ev = in.readUInt32();
            else if (f == 14 && wt == 0) c2 = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new StartAetherSceneBattleReq(c1, ev, c2);
    }

    /** GetAetherDivideInfoScRsp (4830): 3=curLineupSlot, 4=trainerLevel, 5=skillList, 6=retcode, 7=lineups, 8=spirits, 11=spCount, 13=endlessIndex */
    public static byte[] encodeGetAetherInfoRsp(int retcode, AetherDivideState st) {
        return encode(out -> {
            if (st.curLineupSlot > 0) out.writeUInt32(3, st.curLineupSlot);
            if (st.trainerLevel > 0) out.writeUInt32(4, st.trainerLevel);
            for (var entry : st.passiveSkillBag.entrySet()) {
                int itemId = entry.getKey();
                int num = entry.getValue();
                int used = countEquippedPassive(st, itemId);
                child(out, 5, encodeAetherSkillItem(itemId, num, used));
            }
            if (retcode != 0) out.writeUInt32(6, retcode);
            for (var entry : st.lineups.entrySet()) {
                child(out, 7, encodeAetherLineup(entry.getKey(), entry.getValue()));
            }
            for (AetherSpiritState sp : st.spirits.values()) {
                child(out, 8, encodeAetherSpirit(sp));
            }
            if (st.spCount > 0) out.writeUInt32(11, st.spCount);
            if (st.endlessIndex > 0) out.writeUInt32(13, st.endlessIndex);
        });
    }

    private static int countEquippedPassive(AetherDivideState st, int itemId) {
        int count = 0;
        for (AetherSpiritState sp : st.spirits.values()) {
            for (int eq : sp.passiveSlots.values()) {
                if (eq == itemId) count++;
            }
        }
        return count;
    }

    /** GetAetherDivideChallengeInfoScRsp (4810): 3=curChallenge, 5=finishedIds, 10=claimedIds, 11=retcode */
    public static byte[] encodeGetAetherChallengeInfoRsp(int retcode, AetherDivideState st) {
        return encode(out -> {
            if (st.curChallengeId > 0) out.writeUInt32(3, st.curChallengeId);
            for (int fid : st.finishedChallengeIds) out.writeUInt32(5, fid);
            for (int cid : st.claimedChallengeRewards) out.writeUInt32(10, cid);
            if (retcode != 0) out.writeUInt32(11, retcode);
        });
    }

    /** EnterAetherDivideSceneScRsp (4801): 15=retcode */
    public static byte[] encodeEnterAetherSceneRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(15, retcode); });
    }

    /** LeaveAetherDivideSceneScRsp (4844): 4=retcode */
    public static byte[] encodeLeaveAetherSceneRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(4, retcode); });
    }

    /** SetAetherDivideLineUpScRsp (4843): 3=retcode, 12=lineup */
    public static byte[] encodeSetAetherLineupRsp(int retcode, int slot, List<Integer> spirits) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(3, retcode);
            child(out, 12, encodeAetherLineup(slot, spirits));
        });
    }

    /** SwitchAetherDivideLineUpSlotScRsp (4832): 13=slot, 15=retcode */
    public static byte[] encodeSwitchAetherLineupSlotRsp(int retcode, int slot) {
        return encode(out -> {
            if (slot > 0) out.writeUInt32(13, slot);
            if (retcode != 0) out.writeUInt32(15, retcode);
        });
    }

    /** AetherDivideSpiritExpUpScRsp (4845): 3=spirit, 5=retcode */
    public static byte[] encodeAetherSpiritExpUpRsp(int retcode, AetherSpiritState spirit) {
        return encode(out -> {
            if (spirit != null) child(out, 3, encodeAetherSpirit(spirit));
            if (retcode != 0) out.writeUInt32(5, retcode);
        });
    }

    /** EquipSkillCoreScRsp (4841): 5=spirit, 12=retcode, 14=skillItem */
    public static byte[] encodeEquipAetherPassiveRsp(int retcode, AetherSpiritState spirit, int itemId, int num, int used) {
        return encode(out -> {
            if (spirit != null) child(out, 5, encodeAetherSpirit(spirit));
            if (retcode != 0) out.writeUInt32(12, retcode);
            if (itemId > 0) child(out, 14, encodeAetherSkillItem(itemId, num, used));
        });
    }

    /** TakeOffSkillCoreScRsp (4828): 6=skillItem, 14=spirit, 15=retcode */
    public static byte[] encodeClearAetherPassiveRsp(int retcode, AetherSpiritState spirit, int itemId, int num, int used) {
        return encode(out -> {
            if (itemId > 0) child(out, 6, encodeAetherSkillItem(itemId, num, used));
            if (spirit != null) child(out, 14, encodeAetherSpirit(spirit));
            if (retcode != 0) out.writeUInt32(15, retcode);
        });
    }

    /** AetherDivideTakeChallengeRewardScRsp (4837): 7=retcode, 10=reward, 12=challengeId */
    public static byte[] encodeAetherTakeChallengeRewardRsp(int retcode, int challengeId, List<GameItem> rewards) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(7, retcode);
            NativeItemList4752.writeField(out, 10, rewards);
            if (challengeId > 0) out.writeUInt32(12, challengeId);
        });
    }

    /** AetherDivideRefreshEndlessScRsp (4839): 9=endlessIndex, 14=retcode */
    public static byte[] encodeAetherRefreshEndlessRsp(int retcode, int endlessIndex) {
        return encode(out -> {
            if (endlessIndex > 0) out.writeUInt32(9, endlessIndex);
            if (retcode != 0) out.writeUInt32(14, retcode);
        });
    }

    /** StartAetherDivideStageBattleScRsp (4821): 3=battleInfo, 10=retcode */
    public static byte[] encodeStartAetherStageBattleRsp(int retcode, int battleId, int stageId, int seed, List<AetherSpiritState> team) {
        return encode(out -> {
            if (retcode == 0) child(out, 3, encodeAetherBattleInfo(battleId, stageId, seed, team));
            if (retcode != 0) out.writeUInt32(10, retcode);
        });
    }

    /** StartAetherDivideChallengeBattleScRsp (4827): 6=battleInfo, 13=retcode */
    public static byte[] encodeStartAetherChallengeBattleRsp(int retcode, int battleId, int stageId, int seed, List<AetherSpiritState> team) {
        return encode(out -> {
            if (retcode == 0) child(out, 6, encodeAetherBattleInfo(battleId, stageId, seed, team));
            if (retcode != 0) out.writeUInt32(13, retcode);
        });
    }

    /** StartAetherDivideSceneBattleScRsp (4815): 2=retcode, 10=battleInfo, 11=castEntityId */
    public static byte[] encodeStartAetherSceneBattleRsp(int retcode, int castEntityId, int battleId, int stageId, int seed, List<AetherSpiritState> team) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(2, retcode);
            if (retcode == 0) child(out, 10, encodeAetherBattleInfo(battleId, stageId, seed, team));
            if (castEntityId > 0) out.writeUInt32(11, castEntityId);
        });
    }
}
