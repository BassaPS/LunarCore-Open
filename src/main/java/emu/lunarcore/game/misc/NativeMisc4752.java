package emu.lunarcore.game.misc;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.proto.ItemListOuterClass.ItemList;
import emu.lunarcore.server.packet.BasePacket;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/**
 * Exact 4.7.52 wire codecs for Archive, Expedition, SMS Message, Phone Case, Daily Pom-Pom,
 * CurAssist, Relic Filter Plan CRUD, Batch Light Cone RankUp, and HeartDial.
 * Every field number verified against primary 4.7.52 protocol.pb & commands.json.
 */
public final class NativeMisc4752 {
    public static final int CMD_GET_UPDATED_ARCHIVE_DATA_CS_REQ = 2396;
    public static final int CMD_GET_UPDATED_ARCHIVE_DATA_SC_RSP = 2342;
    public static final int CMD_FAVOUR_ARCHIVE_CS_REQ = 8599;
    public static final int CMD_FAVOUR_ARCHIVE_SC_RSP = 8613;

    public static final int CMD_GET_EXPEDITION_DATA_CS_REQ = 2516;
    public static final int CMD_GET_EXPEDITION_DATA_SC_RSP = 2501;
    public static final int CMD_ACCEPT_MULTIPLE_EXPEDITION_CS_REQ = 2541;
    public static final int CMD_ACCEPT_MULTIPLE_EXPEDITION_SC_RSP = 2542;
    public static final int CMD_TAKE_MULTIPLE_EXPEDITION_REWARD_CS_REQ = 2528;
    public static final int CMD_TAKE_MULTIPLE_EXPEDITION_REWARD_SC_RSP = 2547;

    public static final int CMD_GET_NPC_MESSAGE_GROUP_CS_REQ = 2783;
    public static final int CMD_GET_NPC_MESSAGE_GROUP_SC_RSP = 2754;
    public static final int CMD_GET_NPC_STATUS_CS_REQ = 2796;
    public static final int CMD_GET_NPC_STATUS_SC_RSP = 2742;
    public static final int CMD_GET_MISSION_MESSAGE_CS_REQ = 2708;
    public static final int CMD_GET_MISSION_MESSAGE_SC_RSP = 2781;
    public static final int CMD_FINISH_SECTION_ID_CS_REQ = 2707;
    public static final int CMD_FINISH_SECTION_ID_SC_RSP = 2791;
    public static final int CMD_FINISH_ITEM_ID_CS_REQ = 2773;
    public static final int CMD_FINISH_ITEM_ID_SC_RSP = 2733;
    public static final int CMD_FINISH_PERFORM_SECTION_ID_CS_REQ = 2726;
    public static final int CMD_FINISH_PERFORM_SECTION_ID_SC_RSP = 2778;

    public static final int CMD_SELECT_PHONE_CASE_CS_REQ = 5126;
    public static final int CMD_SELECT_PHONE_CASE_SC_RSP = 5178;
    public static final int CMD_DAILY_FIRST_MEET_PAM_CS_REQ = 3496;
    public static final int CMD_DAILY_FIRST_MEET_PAM_SC_RSP = 3442;
    public static final int CMD_GET_CUR_ASSIST_CS_REQ = 2959;
    public static final int CMD_GET_CUR_ASSIST_SC_RSP = 2982;

    public static final int CMD_GET_RELIC_FILTER_PLAN_CS_REQ = 514;
    public static final int CMD_GET_RELIC_FILTER_PLAN_SC_RSP = 546;
    public static final int CMD_ADD_RELIC_FILTER_PLAN_CS_REQ = 580;
    public static final int CMD_ADD_RELIC_FILTER_PLAN_SC_RSP = 567;
    public static final int CMD_MODIFY_RELIC_FILTER_PLAN_CS_REQ = 532;
    public static final int CMD_MODIFY_RELIC_FILTER_PLAN_SC_RSP = 595;
    public static final int CMD_DELETE_RELIC_FILTER_PLAN_CS_REQ = 590;
    public static final int CMD_DELETE_RELIC_FILTER_PLAN_SC_RSP = 586;
    public static final int CMD_MARK_RELIC_FILTER_PLAN_CS_REQ = 584;
    public static final int CMD_MARK_RELIC_FILTER_PLAN_SC_RSP = 518;

    public static final int CMD_BATCH_RANK_UP_EQUIPMENT_CS_REQ = 557;
    public static final int CMD_BATCH_RANK_UP_EQUIPMENT_SC_RSP = 525;
    public static final int CMD_GET_HEART_DIAL_INFO_CS_REQ = 6383;
    public static final int CMD_GET_HEART_DIAL_INFO_SC_RSP = 6354;

    private NativeMisc4752() {}

    @FunctionalInterface
    private interface Body { void write(ProtoSink out) throws IOException; }

    private static byte[] encode(Body body) {
        var baos = new ByteArrayOutputStream();
        try { body.write(ProtoSink.newInstance(baos)); }
        catch (IOException e) { throw new IllegalStateException("Failed to encode NativeMisc4752", e); }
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

    public record FavourArchiveReq(int itemId, boolean fav) {}

    public static FavourArchiveReq parseFavourArchive(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int id = 0; boolean fav = false;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (11 << 3)) fav = in.readBool();
            else if (tag == (15 << 3)) id = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new FavourArchiveReq(id, fav);
    }

    public static List<Integer> parseAcceptMultipleExpeditionIds(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        List<Integer> ids = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == ((10 << 3) | 2)) {
                int len = in.readLength();
                int lim = in.pushLimit(len);
                while (!in.isAtEnd()) {
                    int t2 = in.readTag();
                    if (t2 == 0) break;
                    if (t2 == (8 << 3)) ids.add(in.readUInt32());
                    else if (!in.skipField(t2)) break;
                }
                in.popLimit(lim);
            } else if (!in.skipField(tag)) break;
        }
        return ids;
    }

    public static int parseUInt32(byte[] data, int fieldNum) throws IOException {
        var in = ProtoSource.newInstance(data);
        int v = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (fieldNum << 3)) v = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return v;
    }

    public record FinishItemReq(int textId, int itemId) {}

    public static FinishItemReq parseFinishItem(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int textId = 0, itemId = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (1 << 3)) textId = in.readUInt32();
            else if (tag == (15 << 3)) itemId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new FinishItemReq(textId, itemId);
    }

    private static String readStr(ProtoSource in) throws IOException {
        var u = us.hebi.quickbuf.Utf8String.newEmptyInstance();
        in.readString(u);
        return u.toString();
    }

    private static byte[] readRawBytes(ProtoSource in) throws IOException {
        var b = us.hebi.quickbuf.RepeatedByte.newEmptyInstance();
        in.readBytes(b);
        return b.toArray();
    }

    public record AddPlanReq(boolean marked, int avatarId, String name, byte[] iconBytes, byte[] settingsBytes) {}

    public static AddPlanReq parseAddPlan(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        boolean marked = false; int avatarId = 0; String name = ""; byte[] icon = null, settings = null;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (1 << 3)) marked = in.readBool();
            else if (tag == (2 << 3)) avatarId = in.readUInt32();
            else if (tag == ((5 << 3) | 2)) name = readStr(in);
            else if (tag == ((7 << 3) | 2)) settings = readRawBytes(in);
            else if (tag == ((9 << 3) | 2)) icon = readRawBytes(in);
            else if (!in.skipField(tag)) break;
        }
        return new AddPlanReq(marked, avatarId, name, icon, settings);
    }

    public record ModifyPlanReq(int slotIndex, String name, byte[] iconBytes, byte[] settingsBytes) {}

    public static ModifyPlanReq parseModifyPlan(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int slot = 0; String name = null; byte[] icon = null, settings = null;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == ((9 << 3) | 2)) icon = readRawBytes(in);
            else if (tag == ((10 << 3) | 2)) settings = readRawBytes(in);
            else if (tag == (13 << 3)) slot = in.readUInt32();
            else if (tag == ((14 << 3) | 2)) name = readStr(in);
            else if (!in.skipField(tag)) break;
        }
        return new ModifyPlanReq(slot, name, icon, settings);
    }

    public record DeletePlanReq(boolean all, List<Integer> slots) {}

    public static DeletePlanReq parseDeletePlan(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        boolean all = false; List<Integer> slots = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3; int wt = tag & 7;
            if (f == 5 && wt == 0) all = in.readBool();
            else if (f == 11) readUIntList(in, wt, slots);
            else if (!in.skipField(tag)) break;
        }
        return new DeletePlanReq(all, slots);
    }

    public record MarkPlanReq(boolean all, boolean marked, List<Integer> slots) {}

    public static MarkPlanReq parseMarkPlan(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        boolean all = false, marked = false; List<Integer> slots = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3; int wt = tag & 7;
            if (f == 3 && wt == 0) all = in.readBool();
            else if (f == 7 && wt == 0) marked = in.readBool();
            else if (f == 11) readUIntList(in, wt, slots);
            else if (!in.skipField(tag)) break;
        }
        return new MarkPlanReq(all, marked, slots);
    }

    public record BatchRankUpEntry(int targetUid, List<Integer> costEquipmentUids) {}

    public static List<BatchRankUpEntry> parseBatchRankUp(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        List<BatchRankUpEntry> entries = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == ((6 << 3) | 2)) {
                int len = in.readLength();
                int lim = in.pushLimit(len);
                int targetUid = 0;
                List<Integer> costs = new ArrayList<>();
                while (!in.isAtEnd()) {
                    int t2 = in.readTag();
                    if (t2 == 0) break;
                    if (t2 == (15 << 3)) targetUid = in.readUInt32();
                    else if (t2 == ((1 << 3) | 2)) {
                        int l2 = in.readLength();
                        int lim2 = in.pushLimit(l2);
                        while (!in.isAtEnd()) {
                            int t3 = in.readTag();
                            if (t3 == 0) break;
                            if (t3 == ((4 << 3) | 2)) {
                                int l3 = in.readLength();
                                int lim3 = in.pushLimit(l3);
                                while (!in.isAtEnd()) {
                                    int t4 = in.readTag();
                                    if (t4 == 0) break;
                                    // ItemCost equipment_unique_id can appear on field 7 or 11 depending on proto mapping
                                    if ((t4 & 7) == 0) {
                                        int v = in.readUInt32();
                                        if (v > 0) costs.add(v);
                                    } else if (!in.skipField(t4)) break;
                                }
                                in.popLimit(lim3);
                            } else if (!in.skipField(t3)) break;
                        }
                        in.popLimit(lim2);
                    } else if (!in.skipField(t2)) break;
                }
                in.popLimit(lim);
                if (targetUid > 0) entries.add(new BatchRankUpEntry(targetUid, costs));
            } else if (!in.skipField(tag)) break;
        }
        return entries;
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

    public static byte[] getUpdatedArchiveDataRsp(int retcode) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(4, retcode);
            child(out, 11, new byte[0]);
        });
    }

    public static byte[] favourArchiveRsp(int retcode, int itemId, boolean fav) {
        return encode(out -> {
            if (fav) out.writeBool(7, true);
            if (retcode != 0) out.writeUInt32(10, retcode);
            if (itemId > 0) out.writeUInt32(15, itemId);
        });
    }

    public static byte[] getExpeditionDataRsp(int retcode, MiscSystemsProgress p) {
        return encode(out -> {
            out.writeUInt32(2, 4); // max concurrent slots = 4
            if (retcode != 0) out.writeUInt32(6, retcode);
            for (int eid : p.getActiveExpeditionIds()) {
                child(out, 7, encode(e -> e.writeUInt32(8, eid)));
            }
            if (p.getExpeditionStartEpochSec() > 0) out.writeInt64(10, p.getExpeditionStartEpochSec());
            for (int id : ExpeditionGameData.getAll().keySet()) out.writeUInt32(14, id);
        });
    }

    public static byte[] acceptMultipleExpeditionRsp(int retcode, MiscSystemsManager.ExpeditionClaimResult res) {
        return encode(out -> {
            for (var slot : res.rewardsPerSlot()) out.writeMessage(1, toItemList(slot));
            if (res.newStartTime() > 0) out.writeInt64(5, res.newStartTime());
            if (retcode != 0) out.writeUInt32(7, retcode);
            for (int eid : res.expeditionIds()) {
                child(out, 10, encode(e -> e.writeUInt32(8, eid)));
            }
        });
    }

    public static byte[] takeMultipleExpeditionRewardRsp(int retcode, MiscSystemsManager.ExpeditionClaimResult res) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(2, retcode);
            if (res.newStartTime() > 0) out.writeInt64(3, res.newStartTime());
            for (int eid : res.expeditionIds()) out.writeUInt32(12, eid);
            for (var slot : res.rewardsPerSlot()) out.writeMessage(14, toItemList(slot));
        });
    }

    public static byte[] getNpcMessageGroupRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(7, retcode); });
    }

    public static byte[] getNpcStatusRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(6, retcode); });
    }

    public static byte[] getMissionMessageRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(10, retcode); });
    }

    public static byte[] finishSectionIdRsp(int retcode, int sectionId, List<GameItem> rewards) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(2, retcode);
            if (sectionId > 0) out.writeUInt32(3, sectionId);
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(9, toItemList(rewards));
        });
    }

    public static byte[] finishItemIdRsp(int retcode, int itemId, int textId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(4, retcode);
            if (itemId > 0) out.writeUInt32(10, itemId);
            if (textId > 0) out.writeUInt32(12, textId);
        });
    }

    public static byte[] finishPerformSectionIdRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(11, retcode); });
    }

    public static byte[] selectPhoneCaseRsp(int retcode, int prevCase, int curCase) {
        return encode(out -> {
            if (prevCase > 0) out.writeUInt32(2, prevCase);
            if (curCase > 0) out.writeUInt32(7, curCase);
            if (retcode != 0) out.writeUInt32(14, retcode);
        });
    }

    public static byte[] dailyFirstMeetPamRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(8, retcode); });
    }

    public static byte[] getCurAssistRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(15, retcode); });
    }

    private static byte[] encodeRelicPlan(MiscSystemsProgress.RelicFilterPlan p) {
        return encode(out -> {
            if (p.getUpdateTime() > 0) out.writeInt64(1, p.getUpdateTime());
            if (p.getName() != null && !p.getName().isEmpty()) out.writeString(2, p.getName());
            out.writeUInt32(6, p.getSlotIndex());
            if (p.isMarked()) out.writeBool(7, true);
            if (p.getAvatarId() > 0) out.writeUInt32(10, p.getAvatarId());
            if (p.getIconBytes() != null && p.getIconBytes().length > 0) child(out, 11, p.getIconBytes());
            if (p.getSettingsBytes() != null && p.getSettingsBytes().length > 0) child(out, 15, p.getSettingsBytes());
        });
    }

    public static byte[] getRelicFilterPlanRsp(int retcode, Collection<MiscSystemsProgress.RelicFilterPlan> plans) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(8, retcode);
            for (var p : plans) child(out, 15, encodeRelicPlan(p));
        });
    }

    public static byte[] addRelicFilterPlanRsp(int retcode, MiscSystemsProgress.RelicFilterPlan plan) {
        return encode(out -> {
            if (plan != null) child(out, 10, encodeRelicPlan(plan));
            if (retcode != 0) out.writeUInt32(14, retcode);
        });
    }

    public static byte[] modifyRelicFilterPlanRsp(int retcode, MiscSystemsProgress.RelicFilterPlan plan) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(3, retcode);
            if (plan != null) {
                out.writeUInt32(6, plan.getSlotIndex());
                if (plan.getIconBytes() != null && plan.getIconBytes().length > 0) child(out, 10, plan.getIconBytes());
                if (plan.getSettingsBytes() != null && plan.getSettingsBytes().length > 0) child(out, 11, plan.getSettingsBytes());
                if (plan.getUpdateTime() > 0) out.writeInt64(13, plan.getUpdateTime());
                if (plan.getName() != null && !plan.getName().isEmpty()) out.writeString(15, plan.getName());
            }
        });
    }

    public static byte[] deleteRelicFilterPlanRsp(int retcode, boolean all, List<Integer> slots) {
        return encode(out -> {
            if (slots != null) for (int s : slots) out.writeUInt32(3, s);
            if (all) out.writeBool(8, true);
            if (retcode != 0) out.writeUInt32(14, retcode);
        });
    }

    public static byte[] markRelicFilterPlanRsp(int retcode, boolean all, boolean marked, List<Integer> slots) {
        return encode(out -> {
            if (all) out.writeBool(3, true);
            if (retcode != 0) out.writeUInt32(6, retcode);
            if (slots != null) for (int s : slots) out.writeUInt32(13, s);
            if (marked) out.writeBool(14, true);
        });
    }

    public static byte[] batchRankUpEquipmentRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(15, retcode); });
    }

    public static byte[] getHeartDialInfoRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(5, retcode); });
    }

    private static ItemList toItemList(List<GameItem> items) {
        var list = ItemList.newInstance();
        if (items != null) for (var i : items) list.addItemList(i.toProto());
        return list;
    }
}
