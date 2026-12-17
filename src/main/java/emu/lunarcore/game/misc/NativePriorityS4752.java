package emu.lunarcore.game.misc;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;

import emu.lunarcore.GameConstants;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.data.common.ItemParam;
import emu.lunarcore.proto.ItemListOuterClass.ItemList;
import emu.lunarcore.server.packet.BasePacket;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;
import us.hebi.quickbuf.RepeatedByte;
import us.hebi.quickbuf.Utf8String;

/**
 * Exact 4.7.52 wire codecs for Priority S systems (v69):
 * Level Rewards, Daily Claim All, Quest Optional Reward, Stamina Exchange,
 * Multi-Path & Growth Target, Relic Craft, Relic Preset CRUD, Relic SmartWear CRUD,
 * MazeKillDirect, Offering, CityShop Reward, HeartDial, Summon Delete, MapRotation & Charger.
 * Every opcode and field number verified directly against primary 4.7.52 protocol.pb & commands.json.
 */
public final class NativePriorityS4752 {
    // Step 2: Level Rewards, Daily All, Quest Optional
    public static final int CMD_GET_LEVEL_REWARD_TAKEN_LIST_CS_REQ = 45;
    public static final int CMD_GET_LEVEL_REWARD_TAKEN_LIST_SC_RSP = 85;
    public static final int CMD_GET_LEVEL_REWARD_CS_REQ = 65;
    public static final int CMD_GET_LEVEL_REWARD_SC_RSP = 19;
    public static final int CMD_TAKE_ALL_AP_REWARD_CS_REQ = 3333;
    public static final int CMD_TAKE_ALL_AP_REWARD_SC_RSP = 3307;
    public static final int CMD_TAKE_QUEST_OPTIONAL_REWARD_CS_REQ = 981;
    public static final int CMD_TAKE_QUEST_OPTIONAL_REWARD_SC_RSP = 943;

    // Step 3: Stamina Exchange, Growth, Relic Craft / Preset / SmartWear
    public static final int CMD_EXCHANGE_STAMINA_CS_REQ = 12;
    public static final int CMD_EXCHANGE_STAMINA_SC_RSP = 69;
    public static final int CMD_SET_MULTIPLE_AVATAR_PATHS_CS_REQ = 314;
    public static final int CMD_SET_MULTIPLE_AVATAR_PATHS_SC_RSP = 346;
    public static final int CMD_SET_GROWTH_TARGET_AVATAR_CS_REQ = 321;
    public static final int CMD_SET_GROWTH_TARGET_AVATAR_SC_RSP = 377;
    public static final int CMD_RELIC_CRAFT_CS_REQ = 599;
    public static final int CMD_RELIC_CRAFT_SC_RSP = 520;

    public static final int CMD_RELIC_PRESET_GET_PLAN_CS_REQ = 9846;
    public static final int CMD_RELIC_PRESET_GET_PLAN_SC_RSP = 9859;
    public static final int CMD_RELIC_PRESET_ADD_PLAN_CS_REQ = 9858;
    public static final int CMD_RELIC_PRESET_ADD_PLAN_SC_RSP = 9852;
    public static final int CMD_RELIC_PRESET_UPDATE_PLAN_CS_REQ = 9857;
    public static final int CMD_RELIC_PRESET_UPDATE_PLAN_SC_RSP = 9856;
    public static final int CMD_RELIC_PRESET_DELETE_PLAN_CS_REQ = 9854;
    public static final int CMD_RELIC_PRESET_DELETE_PLAN_SC_RSP = 9855;

    public static final int CMD_RELIC_SMART_WEAR_GET_PLAN_CS_REQ = 8256;
    public static final int CMD_RELIC_SMART_WEAR_GET_PLAN_SC_RSP = 8269;
    public static final int CMD_RELIC_SMART_WEAR_GET_PIN_RELIC_CS_REQ = 8258;
    public static final int CMD_RELIC_SMART_WEAR_GET_PIN_RELIC_SC_RSP = 8253;
    public static final int CMD_RELIC_SMART_WEAR_ADD_PLAN_CS_REQ = 8268;
    public static final int CMD_RELIC_SMART_WEAR_ADD_PLAN_SC_RSP = 8262;
    public static final int CMD_RELIC_SMART_WEAR_UPDATE_PLAN_CS_REQ = 8264;
    public static final int CMD_RELIC_SMART_WEAR_UPDATE_PLAN_SC_RSP = 8265;
    public static final int CMD_RELIC_SMART_WEAR_DELETE_PLAN_CS_REQ = 8267;
    public static final int CMD_RELIC_SMART_WEAR_DELETE_PLAN_SC_RSP = 8266;
    public static final int CMD_RELIC_SMART_WEAR_UPDATE_PIN_RELIC_CS_REQ = 8257;
    public static final int CMD_RELIC_SMART_WEAR_UPDATE_PIN_RELIC_SC_RSP = 8259;
    public static final int CMD_RELIC_SMART_WEAR_DELETE_PIN_RELIC_CS_REQ = 8270;
    public static final int CMD_RELIC_SMART_WEAR_DELETE_PIN_RELIC_SC_RSP = 8254;

    // Step 4: Exploration, MazeKillDirect, Offering, CityShop, HeartDial, MapRotation
    public static final int CMD_MAZE_KILL_DIRECT_CS_REQ = 4159;
    public static final int CMD_MAZE_KILL_DIRECT_SC_RSP = 4182;
    public static final int CMD_DELETE_SUMMON_UNIT_CS_REQ = 1461;
    public static final int CMD_DELETE_SUMMON_UNIT_SC_RSP = 1423;
    public static final int CMD_SUBMIT_OFFERING_ITEM_CS_REQ = 6938;
    public static final int CMD_SUBMIT_OFFERING_ITEM_SC_RSP = 6932;
    public static final int CMD_TAKE_OFFERING_REWARD_CS_REQ = 6934;
    public static final int CMD_TAKE_OFFERING_REWARD_SC_RSP = 6935;
    public static final int CMD_TAKE_CITY_SHOP_REWARD_CS_REQ = 1573;
    public static final int CMD_TAKE_CITY_SHOP_REWARD_SC_RSP = 1533;
    public static final int CMD_CHANGE_SCRIPT_EMOTION_CS_REQ = 6396;
    public static final int CMD_CHANGE_SCRIPT_EMOTION_SC_RSP = 6342;
    public static final int CMD_SUBMIT_EMOTION_ITEM_CS_REQ = 6373;
    public static final int CMD_SUBMIT_EMOTION_ITEM_SC_RSP = 6333;
    public static final int CMD_FINISH_EMOTION_DIALOGUE_CS_REQ = 6307;
    public static final int CMD_FINISH_EMOTION_DIALOGUE_SC_RSP = 6391;
    public static final int CMD_HEART_DIAL_TRACE_SCRIPT_CS_REQ = 6378;
    public static final int CMD_HEART_DIAL_TRACE_SCRIPT_SC_RSP = 6308;
    public static final int CMD_LEAVE_MAP_ROTATION_REGION_CS_REQ = 6826;
    public static final int CMD_LEAVE_MAP_ROTATION_REGION_SC_RSP = 6878;
    public static final int CMD_RESET_MAP_ROTATION_REGION_CS_REQ = 6843;
    public static final int CMD_RESET_MAP_ROTATION_REGION_SC_RSP = 6812;
    public static final int CMD_INTERACT_CHARGER_CS_REQ = 6896;
    public static final int CMD_INTERACT_CHARGER_SC_RSP = 6842;

    private NativePriorityS4752() {}

    @FunctionalInterface
    private interface Body { void write(ProtoSink out) throws IOException; }

    private static byte[] encode(Body body) {
        var baos = new ByteArrayOutputStream();
        try { body.write(ProtoSink.newInstance(baos)); }
        catch (IOException e) { throw new IllegalStateException("Failed to encode NativePriorityS4752", e); }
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

    private static byte[] readBytes(ProtoSource in) throws IOException {
        var b = RepeatedByte.newEmptyInstance();
        in.readBytes(b);
        return b.toArray();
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
        if (items != null) {
            for (var i : items) list.addItemList(i.toProto());
        }
        return list;
    }

    // ==================== Step 2: Level / AP / Optional Quest ====================

    public static byte[] getLevelRewardTakenListRsp(int retcode, List<Integer> takenLevels) {
        return encode(out -> {
            if (takenLevels != null) for (int lv : takenLevels) out.writeUInt32(1, lv);
            if (retcode != 0) out.writeUInt32(12, retcode);
        });
    }

    public record LevelRewardReq(int level, int unlockId) {}

    public static LevelRewardReq parseGetLevelRewardReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int level = 0, unlockId = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (1 << 3)) level = in.readUInt32();
            else if (tag == (9 << 3)) unlockId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new LevelRewardReq(level, unlockId);
    }

    public static byte[] getLevelRewardRsp(int retcode, int level, List<GameItem> rewards) {
        return encode(out -> {
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(9, toItemList(rewards));
            if (level > 0) out.writeUInt32(11, level);
            if (retcode != 0) out.writeUInt32(15, retcode);
        });
    }

    public static byte[] takeAllApRewardRsp(int retcode, List<Integer> claimedLevels, List<GameItem> rewards) {
        return encode(out -> {
            if (claimedLevels != null) for (int lv : claimedLevels) out.writeUInt32(4, lv);
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(7, toItemList(rewards));
            if (retcode != 0) out.writeUInt32(15, retcode);
        });
    }

    public record QuestOptionalReq(int questId, int optionalIndex) {}

    public static QuestOptionalReq parseTakeQuestOptionalRewardReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int questId = 0, opt = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (10 << 3)) questId = in.readUInt32();
            else if (tag == (11 << 3)) opt = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new QuestOptionalReq(questId, opt);
    }

    public static byte[] takeQuestOptionalRewardRsp(int retcode, int questId, List<GameItem> rewards) {
        return encode(out -> {
            if (questId > 0) out.writeUInt32(4, questId);
            if (retcode != 0) out.writeUInt32(11, retcode);
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(12, toItemList(rewards));
        });
    }

    // ==================== Step 3: Stamina / Growth / Relic ====================

    public static byte[] exchangeStaminaRsp(int retcode, int costJade, int staminaAdd, int exchangeTimes, long lastRecoverTime) {
        return encode(out -> {
            if (costJade > 0) {
                byte[] pile = encode(p -> {
                    p.writeUInt32(1, costJade);
                    p.writeUInt32(4, GameConstants.MATERIAL_HCOIN_ID);
                });
                child(out, 4, encode(c -> child(c, 12, pile)));
            }
            if (retcode != 0) out.writeUInt32(5, retcode);
            if (staminaAdd > 0) out.writeUInt32(10, staminaAdd);
            if (exchangeTimes > 0) out.writeUInt32(11, exchangeTimes);
            if (lastRecoverTime > 0) out.writeInt64(14, lastRecoverTime);
        });
    }

    public static List<Integer> parseSetMultipleAvatarPathsReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        List<Integer> paths = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 2) readUIntList(in, wt, paths);
            else if (!in.skipField(tag)) break;
        }
        return paths;
    }

    public static byte[] setMultipleAvatarPathsRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(10, retcode); });
    }

    public record GrowthTargetReq(int targetType, int avatarId, int source, List<Integer> growthList) {}

    public static GrowthTargetReq parseSetGrowthTargetAvatarReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int targetType = 0, avatarId = 0, source = 0;
        List<Integer> list = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 3 && wt == 0) targetType = in.readUInt32();
            else if (f == 5 && wt == 0) avatarId = in.readUInt32();
            else if (f == 9 && wt == 0) source = in.readUInt32();
            else if (f == 13) readUIntList(in, wt, list);
            else if (!in.skipField(tag)) break;
        }
        return new GrowthTargetReq(targetType, avatarId, source, list);
    }

    public static byte[] setGrowthTargetAvatarRsp(int retcode, int avatarId, int targetType, List<Integer> growthList) {
        return encode(out -> {
            if (growthList != null) for (int g : growthList) out.writeEnum(3, g);
            if (avatarId > 0) out.writeUInt32(7, avatarId);
            if (targetType > 0) out.writeUInt32(11, targetType);
            if (retcode != 0) out.writeUInt32(15, retcode);
        });
    }

    public record RelicCraftReq(int relicId, int mainAffixId, List<Integer> subAffixIds) {}

    public static RelicCraftReq parseRelicCraftReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int relicId = 0, mainAffix = 0;
        List<Integer> subAffixes = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (2 << 3)) relicId = in.readUInt32();
            else if (tag == (8 << 3)) mainAffix = in.readUInt32();
            else if (tag == ((14 << 3) | 2)) {
                int len = in.readLength();
                int lim = in.pushLimit(len);
                int key = 0;
                while (!in.isAtEnd()) {
                    int t2 = in.readTag();
                    if (t2 == 0) break;
                    if (t2 == (10 << 3)) key = in.readUInt32();
                    else if (!in.skipField(t2)) break;
                }
                in.popLimit(lim);
                if (key > 0) subAffixes.add(key);
            } else if (!in.skipField(tag)) break;
        }
        return new RelicCraftReq(relicId, mainAffix, subAffixes);
    }

    public static byte[] relicCraftRsp(int retcode, List<GameItem> crafted, List<GameItem> extra) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(4, retcode);
            if (crafted != null && !crafted.isEmpty()) out.writeMessage(6, toItemList(crafted));
            if (extra != null && !extra.isEmpty()) out.writeMessage(11, toItemList(extra));
        });
    }

    // ---- Relic Preset ----

    public static int parseUInt32Field(byte[] data, int field) throws IOException {
        var in = ProtoSource.newInstance(data);
        int val = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (field << 3)) val = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return val;
    }

    public record RelicPresetAddReq(int avatarId, String name, int iconType, int sourceType, List<Integer> relicUids) {}

    public static RelicPresetAddReq parseRelicPresetAddReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int avatarId = 0, iconType = 0, sourceType = 0; String name = "";
        List<Integer> uids = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 3 && wt == 0) avatarId = in.readUInt32();
            else if (f == 5 && wt == 2) name = readStr(in);
            else if (f == 7 && wt == 0) iconType = in.readUInt32();
            else if (f == 12 && wt == 0) sourceType = in.readUInt32();
            else if (f == 15) readUIntList(in, wt, uids);
            else if (!in.skipField(tag)) break;
        }
        return new RelicPresetAddReq(avatarId, name, iconType, sourceType, uids);
    }

    public record RelicPresetUpdateReq(int planId, String name, Integer sourceType, Integer iconType, List<Integer> relicUids) {}

    public static RelicPresetUpdateReq parseRelicPresetUpdateReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int planId = 0; String name = null; Integer sourceType = null, iconType = null; List<Integer> uids = null;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == ((1 << 3) | 2)) {
                int len = in.readLength();
                int lim = in.pushLimit(len);
                uids = new ArrayList<>();
                while (!in.isAtEnd()) {
                    int t2 = in.readTag();
                    if (t2 == 0) break;
                    int f2 = t2 >>> 3, wt2 = t2 & 7;
                    if (f2 == 4) readUIntList(in, wt2, uids);
                    else if (f2 == 8 && wt2 == 0) sourceType = in.readUInt32();
                    else if (f2 == 11 && wt2 == 0) iconType = in.readUInt32();
                    else if (!in.skipField(t2)) break;
                }
                in.popLimit(lim);
            } else if (tag == ((2 << 3) | 2)) {
                name = readStr(in);
            } else if (tag == (11 << 3)) {
                planId = in.readUInt32();
            } else if (!in.skipField(tag)) break;
        }
        return new RelicPresetUpdateReq(planId, name, sourceType, iconType, uids);
    }

    private static byte[] encodePresetPlan(MiscSystemsProgress.RelicPresetPlan p) {
        return encode(out -> {
            if (p.getName() != null && !p.getName().isEmpty()) out.writeString(1, p.getName());
            if (p.getSourceType() != 0) out.writeEnum(3, p.getSourceType());
            if (p.getAvatarId() > 0) out.writeUInt32(9, p.getAvatarId());
            if (p.getPlanId() > 0) out.writeUInt32(14, p.getPlanId());
            if (p.getRelicUids() != null) for (int uid : p.getRelicUids()) out.writeUInt32(15, uid);
        });
    }

    public static byte[] relicPresetGetPlanRsp(int retcode, int avatarId, List<MiscSystemsProgress.RelicPresetPlan> plans) {
        return encode(out -> {
            if (avatarId > 0) out.writeUInt32(3, avatarId);
            if (plans != null) for (var p : plans) child(out, 5, encodePresetPlan(p));
            if (retcode != 0) out.writeUInt32(9, retcode);
        });
    }

    public static byte[] relicPresetAddPlanRsp(int retcode, MiscSystemsProgress.RelicPresetPlan plan) {
        return encode(out -> {
            if (plan != null) child(out, 11, encodePresetPlan(plan));
            if (retcode != 0) out.writeUInt32(12, retcode);
        });
    }

    public static byte[] relicPresetUpdatePlanRsp(int retcode, MiscSystemsProgress.RelicPresetPlan plan) {
        return encode(out -> {
            if (plan != null) {
                if (plan.getPlanId() > 0) out.writeUInt32(11, plan.getPlanId());
                if (plan.getName() != null && !plan.getName().isEmpty()) out.writeString(12, plan.getName());
            }
            if (retcode != 0) out.writeUInt32(14, retcode);
            if (plan != null) {
                child(out, 15, encode(u -> {
                    if (plan.getRelicUids() != null) for (int uid : plan.getRelicUids()) u.writeUInt32(4, uid);
                    if (plan.getSourceType() != 0) u.writeEnum(8, plan.getSourceType());
                    if (plan.getIconType() != 0) u.writeEnum(11, plan.getIconType());
                }));
            }
        });
    }

    public static byte[] relicPresetDeletePlanRsp(int retcode, int planId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(9, retcode);
            if (planId > 0) out.writeUInt32(10, planId);
        });
    }

    // ---- Relic SmartWear ----

    public record SmartWearPlanMsg(int planId, int avatarId, List<Integer> insideList, List<Integer> outsideList) {}

    public static SmartWearPlanMsg parseSmartWearPlanWrapper(byte[] data, int wrapperField) throws IOException {
        var in = ProtoSource.newInstance(data);
        int planId = 0, avatarId = 0;
        List<Integer> inside = new ArrayList<>(), outside = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == ((wrapperField << 3) | 2)) {
                int len = in.readLength();
                int lim = in.pushLimit(len);
                while (!in.isAtEnd()) {
                    int t2 = in.readTag();
                    if (t2 == 0) break;
                    int f2 = t2 >>> 3, wt2 = t2 & 7;
                    if (f2 == 2 && wt2 == 0) planId = in.readUInt32();
                    else if (f2 == 9 && wt2 == 0) avatarId = in.readUInt32();
                    else if (f2 == 12) readUIntList(in, wt2, inside);
                    else if (f2 == 14) readUIntList(in, wt2, outside);
                    else if (!in.skipField(t2)) break;
                }
                in.popLimit(lim);
            } else if (!in.skipField(tag)) break;
        }
        return new SmartWearPlanMsg(planId, avatarId, inside, outside);
    }

    private static byte[] encodeSmartWearPlan(MiscSystemsProgress.SmartWearPlan p) {
        return encode(out -> {
            if (p.getPlanId() > 0) out.writeUInt32(2, p.getPlanId());
            if (p.getAvatarId() > 0) out.writeUInt32(9, p.getAvatarId());
            if (p.getInsideRelicList() != null) for (int v : p.getInsideRelicList()) out.writeUInt32(12, v);
            if (p.getOutsideRelicList() != null) for (int v : p.getOutsideRelicList()) out.writeUInt32(14, v);
        });
    }

    public static byte[] relicSmartWearGetPlanRsp(int retcode, int avatarId, List<MiscSystemsProgress.SmartWearPlan> plans) {
        return encode(out -> {
            if (avatarId > 0) out.writeUInt32(1, avatarId);
            if (retcode != 0) out.writeUInt32(2, retcode);
            if (plans != null) for (var p : plans) child(out, 11, encodeSmartWearPlan(p));
        });
    }

    public static byte[] relicSmartWearAddPlanRsp(int retcode, MiscSystemsProgress.SmartWearPlan plan) {
        return encode(out -> {
            if (plan != null) child(out, 1, encodeSmartWearPlan(plan));
            if (retcode != 0) out.writeUInt32(4, retcode);
        });
    }

    public static byte[] relicSmartWearUpdatePlanRsp(int retcode, MiscSystemsProgress.SmartWearPlan plan) {
        return encode(out -> {
            if (plan != null) child(out, 2, encodeSmartWearPlan(plan));
            if (retcode != 0) out.writeUInt32(3, retcode);
        });
    }

    public static byte[] relicSmartWearDeletePlanRsp(int retcode, int planId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            if (planId > 0) out.writeUInt32(3, planId);
        });
    }

    public record SmartWearSlotMsg(int slotEnum, List<Integer> setIds, List<Integer> mainAffixIds) {}
    public record SmartWearPinMsg(int avatarId, SmartWearSlotMsg slot, List<Integer> relicUids) {}

    private static SmartWearSlotMsg parseSmartWearSlot(ProtoSource in) throws IOException {
        int len = in.readLength();
        int lim = in.pushLimit(len);
        int slotEnum = 0;
        List<Integer> setIds = new ArrayList<>(), mainIds = new ArrayList<>();
        while (!in.isAtEnd()) {
            int t = in.readTag();
            if (t == 0) break;
            int f = t >>> 3, wt = t & 7;
            if (f == 3) readUIntList(in, wt, setIds);
            else if (f == 4) readUIntList(in, wt, mainIds);
            else if (f == 9 && wt == 0) slotEnum = in.readUInt32();
            else if (!in.skipField(t)) break;
        }
        in.popLimit(lim);
        return new SmartWearSlotMsg(slotEnum, setIds, mainIds);
    }

    public static SmartWearPinMsg parseSmartWearUpdatePinReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int avatarId = 0;
        SmartWearSlotMsg slot = new SmartWearSlotMsg(0, List.of(), List.of());
        List<Integer> uids = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == ((14 << 3) | 2)) {
                int len = in.readLength();
                int lim = in.pushLimit(len);
                while (!in.isAtEnd()) {
                    int t2 = in.readTag();
                    if (t2 == 0) break;
                    int f2 = t2 >>> 3, wt2 = t2 & 7;
                    if (f2 == 6) readUIntList(in, wt2, uids);
                    else if (f2 == 9 && wt2 == 2) slot = parseSmartWearSlot(in);
                    else if (f2 == 13 && wt2 == 0) avatarId = in.readUInt32();
                    else if (!in.skipField(t2)) break;
                }
                in.popLimit(lim);
            } else if (!in.skipField(tag)) break;
        }
        return new SmartWearPinMsg(avatarId, slot, uids);
    }

    public record SmartWearDeletePinReq(int avatarId, boolean deleteAll, List<SmartWearSlotMsg> slots) {}

    public static SmartWearDeletePinReq parseSmartWearDeletePinReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int avatarId = 0; boolean deleteAll = false;
        List<SmartWearSlotMsg> slots = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == ((3 << 3) | 2)) slots.add(parseSmartWearSlot(in));
            else if (tag == (4 << 3)) avatarId = in.readUInt32();
            else if (tag == (9 << 3)) deleteAll = in.readBool();
            else if (!in.skipField(tag)) break;
        }
        return new SmartWearDeletePinReq(avatarId, deleteAll, slots);
    }

    private static byte[] encodeSmartWearSlot(int slotEnum, List<Integer> setIds, List<Integer> mainAffixIds) {
        return encode(out -> {
            if (setIds != null) for (int v : setIds) out.writeUInt32(3, v);
            if (mainAffixIds != null) for (int v : mainAffixIds) out.writeUInt32(4, v);
            if (slotEnum != 0) out.writeEnum(9, slotEnum);
        });
    }

    private static byte[] encodeSmartWearPin(MiscSystemsProgress.SmartWearPin p) {
        return encode(out -> {
            if (p.getRelicUids() != null) for (int uid : p.getRelicUids()) out.writeUInt32(6, uid);
            child(out, 9, encodeSmartWearSlot(p.getSlotEnum(), p.getSetIds(), p.getMainAffixIds()));
            if (p.getAvatarId() > 0) out.writeUInt32(13, p.getAvatarId());
        });
    }

    public static byte[] relicSmartWearGetPinRsp(int retcode, int avatarId, List<MiscSystemsProgress.SmartWearPin> pins) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            if (pins != null) for (var p : pins) child(out, 13, encodeSmartWearPin(p));
            if (avatarId > 0) out.writeUInt32(14, avatarId);
        });
    }

    public static byte[] relicSmartWearUpdatePinRsp(int retcode, MiscSystemsProgress.SmartWearPin pin) {
        return encode(out -> {
            if (pin != null) child(out, 5, encodeSmartWearPin(pin));
            if (retcode != 0) out.writeUInt32(12, retcode);
        });
    }

    public static byte[] relicSmartWearDeletePinRsp(int retcode, int avatarId, List<SmartWearSlotMsg> slots) {
        return encode(out -> {
            if (slots != null) for (var s : slots) child(out, 9, encodeSmartWearSlot(s.slotEnum(), s.setIds(), s.mainAffixIds()));
            if (avatarId > 0) out.writeUInt32(10, avatarId);
            if (retcode != 0) out.writeUInt32(13, retcode);
        });
    }

    // ==================== Step 4: Exploration / Offering / CityShop / HeartDial ====================

    public static List<Integer> parseMazeKillDirectEntityIds(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        List<Integer> ids = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 9) readUIntList(in, wt, ids);
            else if (!in.skipField(tag)) break;
        }
        return ids;
    }

    public static byte[] mazeKillDirectRsp(int retcode, List<Integer> killedIds) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(4, retcode);
            if (killedIds != null) for (int id : killedIds) out.writeUInt32(11, id);
        });
    }

    public static List<Integer> parseDeleteSummonUnitEntityIds(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        List<Integer> ids = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 11) readUIntList(in, wt, ids);
            else if (!in.skipField(tag)) break;
        }
        return ids;
    }

    public static byte[] deleteSummonUnitRsp(int retcode, List<Integer> deletedIds) {
        return encode(out -> {
            if (deletedIds != null) for (int id : deletedIds) out.writeUInt32(2, id);
            if (retcode != 0) out.writeUInt32(3, retcode);
        });
    }

    // ---- Offering ----

    public record SubmitOfferingReq(int offeringId, int interactedPropOrCount) {}

    public static SubmitOfferingReq parseSubmitOfferingReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int offeringId = 0, extra = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (9 << 3)) offeringId = in.readUInt32();
            else if (tag == (10 << 3)) extra = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new SubmitOfferingReq(offeringId, extra);
    }

    public record TakeOfferingRewardReq(int offeringId, int interactedProp, List<Integer> levels) {}

    public static TakeOfferingRewardReq parseTakeOfferingRewardReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int offeringId = 0, prop = 0;
        List<Integer> levels = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 6 && wt == 0) prop = in.readUInt32();
            else if (f == 14 && wt == 0) offeringId = in.readUInt32();
            else if (f == 15) readUIntList(in, wt, levels);
            else if (!in.skipField(tag)) break;
        }
        return new TakeOfferingRewardReq(offeringId, prop, levels);
    }

    public static byte[] encodeOfferingInfo(MiscSystemsManager.OfferingSnapshot s) {
        return encode(out -> {
            if (s.level() > 0) out.writeUInt32(3, s.level());
            out.writeUInt32(5, s.offeringId());
            if (s.levelExpRemainder() > 0) out.writeUInt32(6, s.levelExpRemainder());
            out.writeEnum(13, 2); // OFFERING_STATE_OPEN
            if (s.takenLevels() != null) for (int lv : s.takenLevels()) out.writeUInt32(14, lv);
            if (s.totalExp() > 0) out.writeUInt32(15, s.totalExp());
        });
    }

    public static byte[] getOfferingInfoRsp(int retcode, List<MiscSystemsManager.OfferingSnapshot> snapshots) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(8, retcode);
            if (snapshots != null) {
                for (var s : snapshots) child(out, 14, encodeOfferingInfo(s));
            }
        });
    }

    public static byte[] submitOfferingItemRsp(int retcode, MiscSystemsManager.OfferingSnapshot s) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(3, retcode);
            if (s != null) child(out, 9, encodeOfferingInfo(s));
        });
    }

    public static byte[] takeOfferingRewardRsp(int retcode, MiscSystemsManager.OfferingSnapshot s, List<GameItem> rewards) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(6, retcode);
            if (s != null) child(out, 12, encodeOfferingInfo(s));
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(15, toItemList(rewards));
        });
    }

    // ---- CityShop ----

    public record TakeCityShopRewardReq(int shopId, int level) {}

    public static TakeCityShopRewardReq parseTakeCityShopRewardReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int shopId = 0, level = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (12 << 3)) level = in.readUInt32();
            else if (tag == (13 << 3)) shopId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new TakeCityShopRewardReq(shopId, level);
    }

    public static byte[] takeCityShopRewardRsp(int retcode, int shopId, int level, List<GameItem> rewards) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            if (shopId > 0) out.writeUInt32(6, shopId);
            if (level > 0) out.writeUInt32(10, level);
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(15, toItemList(rewards));
        });
    }

    // ---- HeartDial / Clockwork ----

    public static byte[] getHeartDialInfoRsp(int retcode, MiscSystemsProgress p) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(5, retcode);
            for (int dlgId : p.getHeartDialFinishedDialogues()) {
                child(out, 6, encode(d -> {
                    d.writeBool(4, true);
                    d.writeUInt32(11, dlgId);
                }));
            }
            if (p.getHeartDialTracedScriptId() > 0) {
                child(out, 9, encode(t -> {
                    if (p.getHeartDialTracedStep() > 0) t.writeUInt32(3, p.getHeartDialTracedStep());
                    t.writeUInt32(14, p.getHeartDialTracedScriptId());
                }));
            }
            for (var s : p.getHeartDialScripts().values()) {
                child(out, 12, encode(sc -> {
                    if (s.isItemSubmitted()) sc.writeBool(3, true);
                    sc.writeUInt32(5, s.getScriptId());
                    if (s.isUnlocked()) sc.writeBool(8, true);
                    if (s.getCurEmotionType() > 0) sc.writeEnum(12, s.getCurEmotionType());
                    if (s.getStep() > 0) sc.writeEnum(15, s.getStep());
                }));
            }
            out.writeEnum(13, 1); // HEART_DIAL_UNLOCK_STATUS_UNLOCK_SINGLE
        });
    }

    public record ChangeEmotionReq(int targetEmotion, int scriptId, int dialId) {}

    public static ChangeEmotionReq parseChangeScriptEmotionReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int emo = 0, scriptId = 0, dialId = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (1 << 3)) emo = in.readUInt32();
            else if (tag == (7 << 3)) scriptId = in.readUInt32();
            else if (tag == (9 << 3)) dialId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new ChangeEmotionReq(emo, scriptId, dialId);
    }

    public static byte[] changeScriptEmotionRsp(int retcode, int scriptId, int emotion) {
        return encode(out -> {
            if (scriptId > 0) out.writeUInt32(11, scriptId);
            if (emotion > 0) out.writeEnum(12, emotion);
            if (retcode != 0) out.writeUInt32(13, retcode);
        });
    }

    public record SubmitEmotionItemReq(int scriptId, List<ItemParam> items) {}

    public static SubmitEmotionItemReq parseSubmitEmotionItemReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int scriptId = 0;
        List<ItemParam> items = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (5 << 3)) scriptId = in.readUInt32();
            else if (tag == ((13 << 3) | 2)) {
                int len = in.readLength();
                int lim = in.pushLimit(len);
                while (!in.isAtEnd()) {
                    int t2 = in.readTag();
                    if (t2 == 0) break;
                    if (t2 == ((10 << 3) | 2)) {
                        int l2 = in.readLength();
                        int lim2 = in.pushLimit(l2);
                        int itemId = 0, num = 0;
                        while (!in.isAtEnd()) {
                            int t3 = in.readTag();
                            if (t3 == 0) break;
                            if (t3 == (5 << 3)) num = in.readUInt32();
                            else if (t3 == (15 << 3)) itemId = in.readUInt32();
                            else if (!in.skipField(t3)) break;
                        }
                        in.popLimit(lim2);
                        if (itemId > 0 && num > 0) items.add(new ItemParam(itemId, num));
                    } else if (!in.skipField(t2)) break;
                }
                in.popLimit(lim);
            } else if (!in.skipField(tag)) break;
        }
        return new SubmitEmotionItemReq(scriptId, items);
    }

    public static byte[] submitEmotionItemRsp(int retcode, int scriptId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(8, retcode);
            if (scriptId > 0) out.writeUInt32(9, scriptId);
        });
    }

    public record FinishEmotionDialogueReq(int scriptId, int dialogueId, int dialId) {}

    public static FinishEmotionDialogueReq parseFinishEmotionDialogueReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int scriptId = 0, dlgId = 0, dialId = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (2 << 3)) scriptId = in.readUInt32();
            else if (tag == (7 << 3)) dlgId = in.readUInt32();
            else if (tag == (8 << 3)) dialId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new FinishEmotionDialogueReq(scriptId, dlgId, dialId);
    }

    public static byte[] finishEmotionDialogueRsp(int retcode, int scriptId, int dialogueId, List<GameItem> rewards) {
        return encode(out -> {
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(4, toItemList(rewards));
            if (scriptId > 0) out.writeUInt32(9, scriptId);
            if (retcode != 0) out.writeUInt32(13, retcode);
            if (dialogueId > 0) out.writeUInt32(14, dialogueId);
        });
    }

    public record TraceScriptReq(int scriptId, int step) {}

    public static TraceScriptReq parseHeartDialTraceScriptReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int scriptId = 0, step = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == ((14 << 3) | 2)) {
                int len = in.readLength();
                int lim = in.pushLimit(len);
                while (!in.isAtEnd()) {
                    int t2 = in.readTag();
                    if (t2 == 0) break;
                    if (t2 == (3 << 3)) step = in.readUInt32();
                    else if (t2 == (14 << 3)) scriptId = in.readUInt32();
                    else if (!in.skipField(t2)) break;
                }
                in.popLimit(lim);
            } else if (!in.skipField(tag)) break;
        }
        return new TraceScriptReq(scriptId, step);
    }

    public static byte[] heartDialTraceScriptRsp(int retcode, int scriptId, int step) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            child(out, 3, encode(t -> {
                if (step > 0) t.writeUInt32(3, step);
                if (scriptId > 0) t.writeUInt32(14, scriptId);
            }));
        });
    }

    // ---- MapRotation & Charger ----

    public static byte[] extractRawMessageField(byte[] data, int field) throws IOException {
        var in = ProtoSource.newInstance(data);
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == ((field << 3) | 2)) return readBytes(in);
            if (!in.skipField(tag)) break;
        }
        return null;
    }

    public static byte[] leaveMapRotationRegionRsp(int retcode, int clientPosVersion, byte[] motionBytes) {
        return encode(out -> {
            if (clientPosVersion > 0) out.writeUInt32(2, clientPosVersion);
            if (retcode != 0) out.writeUInt32(7, retcode);
            if (motionBytes != null && motionBytes.length > 0) child(out, 14, motionBytes);
        });
    }

    public static byte[] resetMapRotationRegionRsp(int retcode, int clientPosVersion, byte[] motionBytes) {
        return encode(out -> {
            if (clientPosVersion > 0) out.writeUInt32(1, clientPosVersion);
            if (motionBytes != null && motionBytes.length > 0) child(out, 3, motionBytes);
            if (retcode != 0) out.writeUInt32(6, retcode);
        });
    }

    public static byte[] interactChargerRsp(int retcode, byte[] chargerInfoBytes, int curEnergy, int maxEnergy) {
        return encode(out -> {
            if (chargerInfoBytes != null && chargerInfoBytes.length > 0) child(out, 8, chargerInfoBytes);
            if (retcode != 0) out.writeUInt32(11, retcode);
            child(out, 14, encode(e -> {
                if (curEnergy > 0) e.writeUInt32(1, curEnergy);
                if (maxEnergy > 0) e.writeUInt32(2, maxEnergy);
            }));
        });
    }
}
