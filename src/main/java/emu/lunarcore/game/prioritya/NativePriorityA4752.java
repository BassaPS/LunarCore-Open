package emu.lunarcore.game.prioritya;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;

import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.ItemListOuterClass.ItemList;
import emu.lunarcore.server.packet.BasePacket;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;
import us.hebi.quickbuf.Utf8String;

/**
 * Exact 4.7.52 wire codecs for Priority A systems (v70).
 * Every opcode and field number verified directly against primary 4.7.52 protocol.pb & commands.json.
 */
public final class NativePriorityA4752 {
    // Story / Mission / Talk / Raid / Pam
    public static final int CMD_SYNC_TASK_CS_REQ = 1233;
    public static final int CMD_SYNC_TASK_SC_RSP = 1207;
    public static final int CMD_GET_TALK_EVENT_REWARD_CS_REQ = 2196;
    public static final int CMD_TAKE_TALK_REWARD_SC_RSP = 2142;
    public static final int CMD_GET_SAVE_RAID_CS_REQ = 2223;
    public static final int CMD_GET_SAVE_RAID_SC_RSP = 2241;
    public static final int CMD_TAKE_CHALLENGE_RAID_REWARD_CS_REQ = 2227;
    public static final int CMD_TAKE_CHALLENGE_RAID_REWARD_SC_RSP = 2222;
    public static final int CMD_ACCEPTED_PAM_MISSION_EXPIRE_CS_REQ = 4083;
    public static final int CMD_ACCEPTED_PAM_MISSION_EXPIRE_SC_RSP = 4054;
    public static final int CMD_RAID_COLLECTION_DATA_CS_REQ = 6946;
    public static final int CMD_RAID_COLLECTION_DATA_SC_RSP = 6959;
    public static final int CMD_RAID_COLLECTION_ENTER_NEXT_RAID_CS_REQ = 6952;
    public static final int CMD_RAID_COLLECTION_ENTER_NEXT_RAID_SC_RSP = 6954;

    // TrainVisitor / RollShop / WolfBro
    public static final int CMD_GET_TRAIN_VISITOR_REGISTER_CS_REQ = 3707;
    public static final int CMD_GET_TRAIN_VISITOR_REGISTER_SC_RSP = 3791;
    public static final int CMD_TAKE_TRAIN_VISITOR_BEHAVIOR_REWARD_CS_REQ = 3726;
    public static final int CMD_TAKE_TRAIN_VISITOR_BEHAVIOR_REWARD_SC_RSP = 3778;
    public static final int CMD_TRAIN_VISITOR_BEHAVIOR_FINISH_CS_REQ = 3783;
    public static final int CMD_TRAIN_VISITOR_BEHAVIOR_FINISH_SC_RSP = 3754;
    public static final int CMD_GET_ROLL_SHOP_INFO_CS_REQ = 6906;
    public static final int CMD_GET_ROLL_SHOP_INFO_SC_RSP = 6919;
    public static final int CMD_TAKE_ROLL_SHOP_REWARD_CS_REQ = 6914;
    public static final int CMD_TAKE_ROLL_SHOP_REWARD_SC_RSP = 6915;
    public static final int CMD_DO_GACHA_IN_ROLL_SHOP_CS_REQ = 6918;
    public static final int CMD_DO_GACHA_IN_ROLL_SHOP_SC_RSP = 6912;
    public static final int CMD_GET_WOLF_BRO_SHOOTING_DATA_CS_REQ = 4119;
    public static final int CMD_GET_GUN_PLAY_DATA_SC_RSP = 4175;
    public static final int CMD_UPDATE_WOLF_BRO_SHOOTING_DATA_CS_REQ = 4115;
    public static final int CMD_UPDATE_GUN_PLAY_DATA_SC_RSP = 4136;

    // BattlePass / Profile / Gender / Preset Lineup
    public static final int CMD_BUY_BP_LEVEL_CS_REQ = 3033;
    public static final int CMD_BUY_BP_LEVEL_SC_RSP = 3007;
    public static final int CMD_TAKE_BP_REWARD_CS_REQ = 3042;
    public static final int CMD_TAKE_BP_REWARD_SC_RSP = 3073;
    public static final int CMD_TAKE_ALL_BP_REWARD_CS_REQ = 3091;
    public static final int CMD_TAKE_ALL_BP_REWARD_SC_RSP = 3026;
    public static final int CMD_BATTLE_PASS_INFO_NOTIFY = 3083;
    public static final int CMD_SET_GENDER_CS_REQ = 37;
    public static final int CMD_SET_GENDER_SC_RSP = 63;
    public static final int CMD_MARK_PRESET_LINEUP_CS_REQ = 779;
    public static final int CMD_MARK_PRESET_LINEUP_SC_RSP = 721;
    public static final int CMD_SET_IS_DISPLAY_AVATAR_INFO_CS_REQ = 2807;
    public static final int CMD_SET_IS_DISPLAY_AVATAR_INFO_SC_RSP = 2891;
    public static final int CMD_SET_PERSONAL_CARD_CS_REQ = 2812;
    public static final int CMD_SET_PERSONAL_CARD_SC_RSP = 2869;

    // Friend / Assist / Chat / Emoji
    public static final int CMD_SET_ASSIST_CS_REQ = 2977;
    public static final int CMD_SET_ASSIST_SC_RSP = 2909;
    public static final int CMD_TAKE_ASSIST_REWARD_CS_REQ = 2937;
    public static final int CMD_TAKE_ASSIST_REWARD_SC_RSP = 2963;
    public static final int CMD_ADD_BLACKLIST_CS_REQ = 2904;
    public static final int CMD_ADD_BLACKLIST_SC_RSP = 2988;
    public static final int CMD_DELETE_BLACKLIST_CS_REQ = 2919;
    public static final int CMD_DELETE_BLACKLIST_SC_RSP = 2975;
    public static final int CMD_SET_FRIEND_REMARK_NAME_CS_REQ = 2956;
    public static final int CMD_SET_FRIEND_REMARK_NAME_SC_RSP = 2945;
    public static final int CMD_SET_FRIEND_MARK_CS_REQ = 2968;
    public static final int CMD_SET_FRIEND_MARK_SC_RSP = 2914;
    public static final int CMD_SET_ALLOW_OTHER_APPLY_FRIEND_CS_REQ = 2997;
    public static final int CMD_SET_FORBID_OTHER_APPLY_FRIEND_SC_RSP = 2906;
    public static final int CMD_GET_CHAT_EMOJI_LIST_SC_RSP = 3978;
    public static final int CMD_GET_CHAT_FRIEND_HISTORY_CS_REQ = 3907;
    public static final int CMD_GET_CHAT_FRIEND_HISTORY_SC_RSP = 3991;
    public static final int CMD_MARK_CHAT_EMOJI_CS_REQ = 3908;
    public static final int CMD_MARK_CHAT_EMOJI_SC_RSP = 3981;
    public static final int CMD_BATCH_MARK_CHAT_EMOJI_CS_REQ = 3943;
    public static final int CMD_BATCH_MARK_CHAT_EMOJI_SC_RSP = 3912;
    public static final int CMD_GET_LOGIN_CHAT_INFO_CS_REQ = 3969;
    public static final int CMD_GET_LOGIN_CHAT_INFO_SC_RSP = 3904;

    private NativePriorityA4752() {}

    @FunctionalInterface
    private interface Body { void write(ProtoSink out) throws IOException; }

    private static byte[] encode(Body body) {
        var baos = new ByteArrayOutputStream();
        try { body.write(ProtoSink.newInstance(baos)); }
        catch (IOException e) { throw new IllegalStateException("Failed to encode NativePriorityA4752", e); }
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

    private static String readStr(ProtoSource in) throws IOException {
        var u = Utf8String.newEmptyInstance();
        in.readString(u);
        return u.toString();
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

    private static ItemList toItemList(List<GameItem> items) {
        var list = ItemList.newInstance();
        if (items != null) for (var i : items) list.addItemList(i.toProto());
        return list;
    }

    public static int parseUInt32(byte[] data, int field) throws IOException {
        var in = ProtoSource.newInstance(data);
        int v = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (field << 3)) v = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return v;
    }

    public static boolean parseBool(byte[] data, int field) throws IOException {
        var in = ProtoSource.newInstance(data);
        boolean v = false;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (field << 3)) v = in.readBool();
            else if (!in.skipField(tag)) break;
        }
        return v;
    }

    public static String parseString(byte[] data, int field) throws IOException {
        var in = ProtoSource.newInstance(data);
        String v = "";
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == ((field << 3) | 2)) v = readStr(in);
            else if (!in.skipField(tag)) break;
        }
        return v;
    }

    public static List<Integer> parseUIntList(byte[] data, int field) throws IOException {
        var in = ProtoSource.newInstance(data);
        List<Integer> list = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == field) readUIntList(in, wt, list);
            else if (!in.skipField(tag)) break;
        }
        return list;
    }

    // ==================== Step 2: Story / Talk / Raid / Pam ====================

    public static byte[] syncTaskRsp(int retcode, String key) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(4, retcode);
            if (key != null && !key.isEmpty()) out.writeString(12, key);
        });
    }

    public static byte[] takeTalkRewardRsp(int retcode, int talkEventId, List<GameItem> rewards) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(4, toItemList(rewards));
            if (talkEventId > 0) out.writeUInt32(6, talkEventId);
        });
    }

    public record SaveRaidReq(int raidId, int worldLevel) {}

    public static SaveRaidReq parseGetSaveRaidReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int raidId = 0, wl = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (1 << 3)) raidId = in.readUInt32();
            else if (tag == (7 << 3)) wl = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new SaveRaidReq(raidId, wl);
    }

    public static byte[] getSaveRaidRsp(int retcode, PriorityAProgress.SaveRaidState s) {
        return encode(out -> {
            if (s != null && s.isSaveData()) out.writeBool(2, true);
            if (s != null && s.getRaidId() > 0) out.writeUInt32(6, s.getRaidId());
            if (retcode != 0) out.writeUInt32(8, retcode);
            if (s != null && s.getWorldLevel() > 0) out.writeUInt32(11, s.getWorldLevel());
        });
    }

    public static byte[] takeChallengeRaidRewardRsp(int retcode, int rewardId, List<GameItem> rewards) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(3, retcode);
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(7, toItemList(rewards));
            if (rewardId > 0) out.writeUInt32(14, rewardId);
        });
    }

    public static byte[] acceptedPamMissionExpireRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(13, retcode); });
    }

    public static byte[] raidCollectionDataRsp(int retcode, List<Integer> clearedIds) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(4, retcode);
            if (clearedIds != null) {
                for (int cid : clearedIds) child(out, 5, encode(e -> e.writeUInt32(11, cid)));
            }
        });
    }

    public record EnterNextCollectionRaidReq(int raidId, int worldLevel, int isSave) {}

    public static EnterNextCollectionRaidReq parseEnterNextCollectionRaidReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int raidId = 0, wl = 0, save = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (6 << 3)) save = in.readUInt32();
            else if (tag == (10 << 3)) raidId = in.readUInt32();
            else if (tag == (11 << 3)) wl = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new EnterNextCollectionRaidReq(raidId, wl, save);
    }

    public static byte[] raidCollectionEnterNextRaidRsp(int retcode, int raidId, int worldLevel, Player player) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(2, retcode);
            if (retcode == 0) {
                child(out, 4, encode(r -> {
                    if (player != null && player.getCurrentLineup() != null) {
                        var lineup = player.getCurrentLineup();
                        child(r, 1, encode(l -> {
                            l.writeUInt32(2, 5);
                            l.writeUInt32(3, lineup.getIndex());
                            l.writeUInt32(10, lineup.getMp());
                        }));
                    }
                    if (raidId > 0) r.writeUInt32(2, raidId);
                    if (worldLevel > 0) r.writeUInt32(11, worldLevel);
                    if (player != null && player.getScene() != null) {
                        var sc = player.getScene();
                        child(r, 13, encode(s -> {
                            s.writeUInt32(1, sc.getWorldId());
                            s.writeUInt32(6, sc.getPlaneId());
                            s.writeUInt32(7, sc.getFloorId());
                            s.writeUInt32(8, sc.getEntryId());
                            s.writeUInt32(11, 1);
                        }));
                    }
                }));
            }
        });
    }

    // ==================== Step 3: TrainVisitor / RollShop / WolfBro ====================

    public static byte[] getTrainVisitorRegisterRsp(int retcode, PriorityAProgress p) {
        return encode(out -> {
            for (int vid : p.getFinishedVisitorIds()) out.writeUInt32(7, vid);
            if (retcode != 0) out.writeUInt32(10, retcode);
            for (var entry : PriorityAGameData.get().trainVisitors().values()) {
                int vid = entry.visitorId();
                boolean finished = p.getFinishedVisitorIds().contains(vid);
                boolean claimed = p.getClaimedVisitorBehaviorIds().contains(vid);
                child(out, 11, encode(v -> {
                    v.writeEnum(1, finished ? 2 : 1);
                    v.writeUInt32(7, vid);
                    if (claimed) v.writeUInt32(8, vid);
                    if (finished) v.writeBool(13, true);
                }));
            }
        });
    }

    public static byte[] takeTrainVisitorBehaviorRewardRsp(int retcode, int visitorId, boolean claimed) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            if (visitorId > 0) out.writeUInt32(8, visitorId);
            if (claimed && visitorId > 0) out.writeUInt32(10, visitorId);
        });
    }

    public static byte[] trainVisitorBehaviorFinishRsp(int retcode, int visitorId, List<GameItem> rewards) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(3, retcode);
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(7, toItemList(rewards));
            if (visitorId > 0) out.writeUInt32(10, visitorId);
        });
    }

    public static byte[] getRollShopInfoRsp(int retcode, PriorityAManager.RollShopInfo info) {
        return encode(out -> {
            if (info != null && info.claimedGroups() != null) {
                for (int g : info.claimedGroups()) out.writeUInt32(1, g);
            }
            if (info != null && info.rollCount() > 0) out.writeUInt32(3, info.rollCount());
            if (retcode != 0) out.writeUInt32(8, retcode);
            if (info != null && info.rollShopId() > 0) out.writeUInt32(13, info.rollShopId());
        });
    }

    public record DoGachaRollShopReq(int gachaCount, int expectedRollCount, int rollShopId) {}

    public static DoGachaRollShopReq parseDoGachaInRollShopReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int gachaCount = 1, curCount = 0, shopId = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (10 << 3)) gachaCount = in.readUInt32();
            else if (tag == (11 << 3)) curCount = in.readUInt32();
            else if (tag == (14 << 3)) shopId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new DoGachaRollShopReq(gachaCount, curCount, shopId);
    }

    public static byte[] doGachaInRollShopRsp(PriorityAManager.RollShopGachaResult res) {
        return encode(out -> {
            if (res.rewards() != null && !res.rewards().isEmpty()) out.writeMessage(1, toItemList(res.rewards()));
            if (res.groupType() > 0) out.writeUInt32(6, res.groupType());
            if (res.retcode() != 0) out.writeUInt32(10, res.retcode());
            if (res.rollShopId() > 0) out.writeUInt32(11, res.rollShopId());
            if (res.rollCount() > 0) out.writeUInt32(13, res.rollCount());
        });
    }

    public static byte[] takeRollShopRewardRsp(PriorityAManager.RollShopRewardResult res) {
        return encode(out -> {
            if (res.groupType() > 0) out.writeUInt32(2, res.groupType());
            if (res.rollShopId() > 0) out.writeUInt32(5, res.rollShopId());
            if (res.rewards() != null && !res.rewards().isEmpty()) out.writeMessage(9, toItemList(res.rewards()));
            if (res.retcode() != 0) out.writeUInt32(10, res.retcode());
        });
    }

    public record UpdateWolfBroReq(int groupId, int level, int score, boolean cleared) {}

    public static UpdateWolfBroReq parseUpdateWolfBroReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int groupId = 0, level = 0, score = 0; boolean cleared = false;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == ((2 << 3) | 2)) {
                int len = in.readLength();
                int lim = in.pushLimit(len);
                while (!in.isAtEnd()) {
                    int t2 = in.readTag();
                    if (t2 == 0) break;
                    if (t2 == (1 << 3)) level = in.readUInt32();
                    else if (t2 == (5 << 3)) score = in.readUInt32();
                    else if (t2 == (9 << 3)) cleared = in.readBool();
                    else if (!in.skipField(t2)) break;
                }
                in.popLimit(lim);
            } else if (tag == (9 << 3)) {
                groupId = in.readUInt32();
            } else if (!in.skipField(tag)) break;
        }
        return new UpdateWolfBroReq(groupId, level, score, cleared);
    }

    private static byte[] encodeWolfBroEntry(PriorityAProgress.WolfBroEntry e) {
        return encode(out -> {
            if (e.getLevel() > 0) out.writeUInt32(1, e.getLevel());
            if (e.getScore() > 0) out.writeUInt32(5, e.getScore());
            if (e.isCleared()) out.writeBool(9, true);
            if (e.getMaxScore() > 0) out.writeUInt32(15, e.getMaxScore());
        });
    }

    public static byte[] getGunPlayDataRsp(int retcode, List<PriorityAProgress.WolfBroEntry> entries) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(4, retcode);
            if (entries != null) for (var e : entries) child(out, 11, encodeWolfBroEntry(e));
        });
    }

    public static byte[] updateGunPlayDataRsp(int retcode, PriorityAProgress.WolfBroEntry entry) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(3, retcode);
            if (entry != null) child(out, 6, encodeWolfBroEntry(entry));
        });
    }

    // ==================== Step 4: BattlePass / Profile / Gender / Lineup ====================

    /** Active BattlePass season ID present in StarRail_4.7.dev client Excel (BattlePassConfig ID 16, Schedule 1000016: 2025-01-15 ~ 2025-02-24). */
    public static final int ACTIVE_BP_ID = 16;

    public static byte[] buyBpLevelRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(12, retcode); });
    }

    public static byte[] battlePassInfoNotify(int level, int exp) {
        return battlePassInfoNotify(ACTIVE_BP_ID, 1, level, exp, 0, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L);
    }

    /**
     * Exact 4.7.52 BattlePassInfoNotify (3083) proven from GameAssembly.dll
     * (BattlePassModule._UpdateBattlePassData 0x1D8C14C0 & _UpdateRewardDatas 0x1D8C2360):
     *   1=taken_free_reward(1..64), 2=taken_premium_reward1(1..64), 3=level,
     *   4=taken_premium_reward2(1..64), 5=taken_premium_ext_reward2(65..70),
     *   7=cur_bp_id, 9=bp_tier_type (1=Free,2=Glory,3=Medal),
     *   10=taken_premium_ext_reward1(65..70), 11=taken_premium_optional(1..64),
     *   12=taken_premium_ext_optional(65..70), 13=taken_free_ext_reward(65..70),
     *   14=cur_week_add_exp_sum, 15=exp.
     */
    public static byte[] battlePassInfoNotify(Player player) {
        var p = player.getPriorityAManager().getProgress();
        p.normalize();
        long free1 = 0L, freeExt = 0L, paid1 = 0L, paidExt = 0L;
        // 4.7.52 BattlePassModule._SyncRewardStatus (RVA 0x1D8C2430) uses 1-indexed level bits:
        // block 0 (lv 1..63): bit (1L << lv); block 1 (lv 64..70): bit (1L << (lv - 64))
        for (int lv : p.getBpClaimedFreeLevels()) {
            if (lv >= 1 && lv <= 63) free1 |= (1L << lv);
            else if (lv >= 64 && lv <= 127) freeExt |= (1L << (lv - 64));
        }
        for (int lv : p.getBpClaimedPremiumLevels()) {
            if (lv >= 1 && lv <= 63) paid1 |= (1L << lv);
            else if (lv >= 64 && lv <= 127) paidExt |= (1L << (lv - 64));
        }
        int tier = p.isBpPremiumUnlocked() ? 2 : 1;
        return battlePassInfoNotify(ACTIVE_BP_ID, tier, p.getBpLevel(), p.getBpExp(), 0,
                free1, paid1, paid1, paid1, freeExt, paidExt, paidExt, paidExt);
    }

    public static byte[] battlePassInfoNotify(int curBpId, int bpTierType, int level, int exp, int weekExp,
            long freeMask, long paid1Mask, long paid2Mask, long optMask,
            long extFreeMask, long extPaid1Mask, long extPaid2Mask, long extOptMask) {
        return encode(out -> {
            if (freeMask != 0L) out.writeUInt64(1, freeMask);
            if (paid1Mask != 0L) out.writeUInt64(2, paid1Mask);
            if (level > 0) out.writeUInt32(3, level);
            if (paid2Mask != 0L) out.writeUInt64(4, paid2Mask);
            if (extPaid2Mask != 0L) out.writeUInt64(5, extPaid2Mask);
            if (curBpId > 0) out.writeUInt32(7, curBpId);
            if (bpTierType > 0) out.writeEnum(9, bpTierType);
            if (extPaid1Mask != 0L) out.writeUInt64(10, extPaid1Mask);
            if (optMask != 0L) out.writeUInt64(11, optMask);
            if (extOptMask != 0L) out.writeUInt64(12, extOptMask);
            if (extFreeMask != 0L) out.writeUInt64(13, extFreeMask);
            if (weekExp > 0) out.writeUInt32(14, weekExp);
            if (exp > 0) out.writeUInt32(15, exp);
        });
    }

    public record TakeBpRewardReq(int type, int level, int optionalId) {}

    public static TakeBpRewardReq parseTakeBpRewardReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int type = 1, level = 0, opt = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (5 << 3)) type = in.readUInt32();
            else if (tag == (7 << 3)) level = in.readUInt32();
            else if (tag == (13 << 3)) opt = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new TakeBpRewardReq(type, level, opt);
    }

    public static byte[] takeBpRewardRsp(int retcode, List<GameItem> rewards) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(8, retcode);
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(13, toItemList(rewards));
        });
    }

    public static Map<Integer, Integer> parseTakeAllBpRewardOptional(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        Map<Integer, Integer> map = new LinkedHashMap<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == ((4 << 3) | 2)) {
                int len = in.readLength();
                int lim = in.pushLimit(len);
                int optId = 0, lv = 0;
                while (!in.isAtEnd()) {
                    int t2 = in.readTag();
                    if (t2 == 0) break;
                    if (t2 == (1 << 3)) optId = in.readUInt32();
                    else if (t2 == (6 << 3)) lv = in.readUInt32();
                    else if (!in.skipField(t2)) break;
                }
                in.popLimit(lim);
                if (lv > 0 && optId > 0) map.put(lv, optId);
            } else if (!in.skipField(tag)) break;
        }
        return map;
    }

    public static byte[] takeAllBpRewardRsp(int retcode, List<GameItem> rewards) {
        return encode(out -> {
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(2, toItemList(rewards));
            if (retcode != 0) out.writeUInt32(15, retcode);
        });
    }

    public static byte[] setGenderRsp(int retcode, int multiPathId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(8, retcode);
            if (multiPathId > 0) out.writeEnum(15, multiPathId);
        });
    }

    public record MarkPresetLineupReq(int index, boolean favourite) {}

    public static MarkPresetLineupReq parseMarkPresetLineupReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int idx = 0; boolean fav = false;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (4 << 3)) idx = in.readUInt32();
            else if (tag == (6 << 3)) fav = in.readBool();
            else if (!in.skipField(tag)) break;
        }
        return new MarkPresetLineupReq(idx, fav);
    }

    public static byte[] markPresetLineupRsp(int retcode, int index, boolean favourite) {
        return encode(out -> {
            if (index > 0) out.writeUInt32(7, index);
            if (favourite) out.writeBool(11, true);
            if (retcode != 0) out.writeUInt32(12, retcode);
        });
    }

    public static byte[] setIsDisplayAvatarInfoRsp(int retcode, boolean display) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(9, retcode);
            if (display) out.writeBool(12, true);
        });
    }

    public static byte[] setPersonalCardRsp(int retcode, int cardId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            if (cardId > 0) out.writeUInt32(14, cardId);
        });
    }

    // ==================== Step 5: Friend / Assist / Chat / Emoji ====================

    public record SetAssistReq(int uid, int avatarId) {}

    public static SetAssistReq parseSetAssistReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int uid = 0, aid = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (8 << 3)) uid = in.readUInt32();
            else if (tag == (10 << 3)) aid = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new SetAssistReq(uid, aid);
    }

    public static byte[] setAssistRsp(int retcode, int uid, int avatarId) {
        return encode(out -> {
            if (uid > 0) out.writeUInt32(4, uid);
            if (avatarId > 0) out.writeUInt32(10, avatarId);
            if (retcode != 0) out.writeUInt32(13, retcode);
        });
    }

    public static byte[] takeAssistRewardRsp(int retcode, List<GameItem> rewards) {
        return encode(out -> {
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(3, toItemList(rewards));
            if (retcode != 0) out.writeUInt32(6, retcode);
        });
    }

    public static byte[] addBlacklistRsp(int retcode, int uid) {
        return encode(out -> {
            if (retcode == 0 && uid > 0) child(out, 4, encode(p -> p.writeUInt32(1, uid)));
            if (retcode != 0) out.writeUInt32(14, retcode);
        });
    }

    public static byte[] deleteBlacklistRsp(int retcode, int uid) {
        return encode(out -> {
            if (uid > 0) out.writeUInt32(2, uid);
            if (retcode != 0) out.writeUInt32(14, retcode);
        });
    }

    public record FriendRemarkReq(int uid, String remark) {}

    public static FriendRemarkReq parseFriendRemarkReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int uid = 0; String remark = "";
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (7 << 3)) uid = in.readUInt32();
            else if (tag == ((10 << 3) | 2)) remark = readStr(in);
            else if (!in.skipField(tag)) break;
        }
        return new FriendRemarkReq(uid, remark);
    }

    public static byte[] setFriendRemarkNameRsp(int retcode, int uid, String remark) {
        return encode(out -> {
            if (uid > 0) out.writeUInt32(4, uid);
            if (retcode != 0) out.writeUInt32(6, retcode);
            if (remark != null && !remark.isEmpty()) out.writeString(15, remark);
        });
    }

    public record FriendMarkReq(int uid, boolean marked) {}

    public static FriendMarkReq parseFriendMarkReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int uid = 0; boolean marked = false;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (1 << 3)) marked = in.readBool();
            else if (tag == (6 << 3)) uid = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new FriendMarkReq(uid, marked);
    }

    public static byte[] setFriendMarkRsp(int retcode, int uid, boolean marked) {
        return encode(out -> {
            if (marked) out.writeBool(8, true);
            if (retcode != 0) out.writeUInt32(9, retcode);
            if (uid > 0) out.writeUInt32(14, uid);
        });
    }

    public static byte[] setForbidOtherApplyFriendRsp(int retcode, boolean forbid) {
        return encode(out -> {
            if (forbid) out.writeBool(6, true);
            if (retcode != 0) out.writeUInt32(11, retcode);
        });
    }

    public static byte[] getChatEmojiListRsp(int retcode, List<Integer> emojiIds) {
        return encode(out -> {
            if (emojiIds != null) for (int id : emojiIds) out.writeUInt32(6, id);
            if (retcode != 0) out.writeUInt32(9, retcode);
        });
    }

    public record MarkEmojiReq(int emojiId, boolean marked) {}

    public static MarkEmojiReq parseMarkChatEmojiReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int emojiId = 0; boolean marked = false;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (7 << 3)) marked = in.readBool();
            else if (tag == (10 << 3)) emojiId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new MarkEmojiReq(emojiId, marked);
    }

    public static byte[] markChatEmojiRsp(int retcode, int emojiId, boolean marked) {
        return encode(out -> {
            if (marked) out.writeBool(3, true);
            if (retcode != 0) out.writeUInt32(8, retcode);
            if (emojiId > 0) out.writeUInt32(12, emojiId);
        });
    }

    public static byte[] batchMarkChatEmojiRsp(int retcode, List<Integer> emojiIds) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            if (emojiIds != null) for (int id : emojiIds) out.writeUInt32(11, id);
        });
    }

    public static byte[] getChatFriendHistoryRsp(int retcode, Map<Integer, Long> history) {
        return encode(out -> {
            if (history != null) {
                for (var e : history.entrySet()) {
                    child(out, 7, encode(h -> {
                        if (e.getValue() > 0) h.writeInt64(2, e.getValue());
                        h.writeUInt32(12, e.getKey());
                    }));
                }
            }
            if (retcode != 0) out.writeUInt32(10, retcode);
        });
    }

    public static byte[] getLoginChatInfoRsp(int retcode, Collection<Integer> contactUids) {
        return encode(out -> {
            if (contactUids != null) for (int uid : contactUids) out.writeUInt32(4, uid);
            if (retcode != 0) out.writeUInt32(11, retcode);
        });
    }
}
