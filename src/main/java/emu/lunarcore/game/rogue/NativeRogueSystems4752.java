package emu.lunarcore.game.rogue;

import emu.lunarcore.proto.ItemCostOuterClass.ItemCost;
import emu.lunarcore.proto.ItemCostListOuterClass.ItemCostList;
import emu.lunarcore.proto.PileItemOuterClass.PileItem;
import emu.lunarcore.server.packet.NativeItemList4752;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/** Exact 4.7.52 wire encoder/decoder for Classic Rogue & shared RogueCommon systems (verified against protocol.pb). */
public final class NativeRogueSystems4752 {
    private NativeRogueSystems4752() {}

    @FunctionalInterface interface Writer { void write(ProtoSink out) throws IOException; }

    private static byte[] encode(Writer w) {
        var bytes = new ByteArrayOutputStream();
        try { w.write(ProtoSink.newInstance(bytes)); }
        catch (IOException e) { throw new IllegalStateException("Rogue 4.7.52 wire encode failed", e); }
        return bytes.toByteArray();
    }

    private static void sub(ProtoSink out, int field, byte[] child) throws IOException {
        out.writeUInt32NoTag((field << 3) | 2);
        out.writeUInt32NoTag(child.length);
        out.writeRawBytes(child);
    }

    private static byte[] costList(int itemId, int num) {
        return ItemCostList.newInstance()
            .addItemList(ItemCost.newInstance().setPileItem(PileItem.newInstance().setItemId(itemId).setItemNum(num)))
            .toByteArray();
    }

    // ---- Talent Tree (1852/1835, 1858/1861) ----
    public static int decodeEnableTalentReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int id = 0;
        while (true) {
            int tag = in.readTag();
            if (tag == 0) return id;
            if ((tag >>> 3) == 6) id = in.readUInt32(); else in.skipField(tag);
        }
    }

    public static byte[] encodeTalentInfoList(Map<Integer, Integer> statusByTalentId) {
        // 4.8.51 FDBDLBAPDBE: 10=repeated OKPIPFKONMG(3=status, 11=talent_id)
        return encode(out -> {
            for (var e : statusByTalentId.entrySet()) {
                sub(out, 10, encode(t -> {
                    t.writeUInt32(3, e.getValue()); // 1=LOCK, 2=UNLOCK, 3=ENABLE
                    t.writeUInt32(11, e.getKey());
                }));
            }
        });
    }

    public static byte[] encodeGetTalentInfoRsp(int retcode, Map<Integer, Integer> statusByTalentId) {
        // 4.8.51 GetRogueTalentInfoScRsp (1820): 6=FDBDLBAPDBE, 11=retcode
        return encode(out -> {
            sub(out, 6, encodeTalentInfoList(statusByTalentId));
            if (retcode != 0) out.writeUInt32(11, retcode);
        });
    }

    public static byte[] encodeEnableTalentRsp(int retcode, Map<Integer, Integer> statusByTalentId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(14, retcode);
            sub(out, 15, encodeTalentInfoList(statusByTalentId));
        });
    }

    // ---- Revive Avatar (1822/1853) ----
    public record ReviveReq(List<Integer> avatarIds, int propEntityId) {}
    public static ReviveReq decodeReviveReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        var ids = new ArrayList<Integer>(); int prop = 0;
        while (true) {
            int tag = in.readTag();
            if (tag == 0) return new ReviveReq(ids, prop);
            int f = tag >>> 3;
            if (f == 11) {
                if ((tag & 7) == 2) {
                    int lim = in.pushLimit(in.readRawVarint32());
                    while (!in.isAtEnd()) ids.add(in.readUInt32());
                    in.popLimit(lim);
                } else ids.add(in.readUInt32());
            } else if (f == 15) prop = in.readUInt32();
            else in.skipField(tag);
        }
    }

    public static byte[] encodeReviveRsp(int retcode) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(5, retcode);
            sub(out, 8, new byte[0]);
        });
    }

    // ---- Aeon Info / Rewards / Dialogue (1889/1827, 1847/1871, 1803/1874) ----
    public record AeonRow(int id, int level, int maxLevel, int exp) {}
    public static byte[] encodeAeonRow(AeonRow row) {
        return encode(out -> {
            out.writeUInt32(1, row.id);
            out.writeUInt32(3, row.maxLevel);
            out.writeUInt32(11, row.exp);
            out.writeUInt32(12, row.level);
        });
    }

    public static byte[] encodeGetAeonInfoRsp(int retcode, List<AeonRow> rows) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(2, retcode);
            for (var r : rows) sub(out, 7, encodeAeonRow(r));
        });
    }

    public record AeonRewardReq(int aeonId, int level) {}
    public static AeonRewardReq decodeTakeAeonRewardReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int aeon = 0, level = 0;
        while (true) {
            int tag = in.readTag();
            if (tag == 0) return new AeonRewardReq(aeon, level);
            int f = tag >>> 3;
            if (f == 3) level = in.readUInt32();
            else if (f == 11) aeon = in.readUInt32();
            else in.skipField(tag);
        }
    }

    public static byte[] encodeTakeAeonRewardRsp(int retcode, int aeonId, int level, List<emu.lunarcore.game.inventory.GameItem> items) {
        return encode(out -> {
            if (level > 0) out.writeUInt32(4, level);
            if (retcode != 0) out.writeUInt32(10, retcode);
            if (aeonId > 0) out.writeUInt32(12, aeonId);
            if (items != null && !items.isEmpty()) sub(out, 15, NativeItemList4752.encode(items));
        });
    }

    public static int decodeFinishAeonDialogueReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int aeon = 0;
        while (true) {
            int tag = in.readTag();
            if (tag == 0) return aeon;
            if ((tag >>> 3) == 13) aeon = in.readUInt32(); else in.skipField(tag);
        }
    }

    public static byte[] encodeFinishAeonDialogueRsp(int retcode, AeonRow row, List<emu.lunarcore.game.inventory.GameItem> items) {
        return encode(out -> {
            if (row != null) sub(out, 9, encodeAeonRow(row));
            if (items != null && !items.isEmpty()) sub(out, 13, NativeItemList4752.encode(items));
            if (retcode != 0) out.writeUInt32(14, retcode);
        });
    }

    // ---- Handbook & Exhibition (4.8.51: 5633/5629) ----
    public static byte[] encodeHandbookDataRsp(int retcode, List<AeonRow> aeons, Map<Integer, List<Integer>> claimedAeonLevels,
            List<Integer> buffs, List<Integer> miracles, List<Integer> claimedMiracles, List<Integer> events, List<Integer> claimedEvents) {
        // 4.8.51 GetRogueHandbookDataScRsp (5629): 5=retcode, 15=NHGJEIHKKHB(4=events, 10=aeons, 11=buffs, 13=miracles)
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(5, retcode);
            sub(out, 15, encode(hb -> {
                for (int ev : events) sub(hb, 4, encode(eo -> {
                    if (claimedEvents.contains(ev)) eo.writeBool(5, true);
                    eo.writeUInt32(8, ev);
                }));
                for (var a : aeons) {
                    sub(hb, 10, encode(ae -> {
                        ae.writeUInt32(1, a.exp);
                        ae.writeUInt32(7, a.id);
                        ae.writeUInt32(8, a.maxLevel);
                        for (int lv : claimedAeonLevels.getOrDefault(a.id, List.of())) ae.writeUInt32(9, lv);
                        ae.writeUInt32(12, a.level);
                    }));
                }
                for (int b : buffs) sub(hb, 11, encode(bo -> bo.writeUInt32(8, b)));
                for (int m : miracles) sub(hb, 13, encode(mo -> {
                    if (claimedMiracles.contains(m)) mo.writeBool(8, true);
                    mo.writeUInt32(10, m);
                }));
            }));
        });
    }

    public static List<Integer> decodeRepeatedUint32(byte[] data, int fieldNum) throws IOException {
        var in = ProtoSource.newInstance(data);
        var list = new ArrayList<Integer>();
        while (true) {
            int tag = in.readTag();
            if (tag == 0) return list;
            if ((tag >>> 3) == fieldNum) {
                if ((tag & 7) == 2) {
                    int lim = in.pushLimit(in.readRawVarint32());
                    while (!in.isAtEnd()) list.add(in.readUInt32());
                    in.popLimit(lim);
                } else list.add(in.readUInt32());
            } else in.skipField(tag);
        }
    }

    public static byte[] encodeTakeMiracleHandbookRsp(int retcode, List<Integer> claimed, List<emu.lunarcore.game.inventory.GameItem> items) {
        return encode(out -> {
            if (items != null && !items.isEmpty()) sub(out, 4, NativeItemList4752.encode(items));
            for (int id : claimed) out.writeUInt32(9, id);
            if (retcode != 0) out.writeUInt32(10, retcode);
        });
    }

    public static byte[] encodeTakeEventHandbookRsp(int retcode, List<Integer> claimed, List<emu.lunarcore.game.inventory.GameItem> items) {
        return encode(out -> {
            if (items != null && !items.isEmpty()) sub(out, 4, NativeItemList4752.encode(items));
            for (int id : claimed) out.writeUInt32(7, id);
            if (retcode != 0) out.writeUInt32(12, retcode);
        });
    }

    public static byte[] encodeRetcodeOnly(int field, int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(field, retcode); });
    }

    // ---- Shop (Buff 5633/5607, 5678/5608; Miracle 5642/5673, 5623/5626; Formula 5658/5661) ----
    public record ShopQueryReq(int propEntityId, boolean refresh) {}
    public static ShopQueryReq decodeShopQuery(byte[] data, int propField, int refreshField) throws IOException {
        var in = ProtoSource.newInstance(data);
        int prop = 0; boolean refresh = false;
        while (true) {
            int tag = in.readTag();
            if (tag == 0) return new ShopQueryReq(prop, refresh);
            int f = tag >>> 3;
            if (f == propField) prop = in.readUInt32();
            else if (f == refreshField) refresh = in.readBool();
            else in.skipField(tag);
        }
    }

    public static byte[] encodeShopBuffList(List<RogueProgress.ShopEntry> entries) {
        return encode(out -> {
            for (var e : entries) {
                sub(out, 14, encode(item -> {
                    sub(item, 4, costList(31, e.cost));
                    if (e.bought) item.writeBool(6, true);
                    item.writeUInt32(9, e.id);
                    item.writeUInt32(14, Math.max(1, e.level));
                }));
            }
        });
    }

    public static byte[] encodeGetShopBuffInfoRsp(int retcode, int refreshCount, int maxRefresh, List<RogueProgress.ShopEntry> entries) {
        return encode(out -> {
            sub(out, 3, costList(31, 50));
            if (retcode != 0) out.writeUInt32(4, retcode);
            out.writeInt32(6, refreshCount);
            out.writeInt32(10, maxRefresh);
            sub(out, 11, encodeShopBuffList(entries));
        });
    }

    public static byte[] encodeBuyShopBuffRsp(int retcode, List<RogueProgress.ShopEntry> entries) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(7, retcode);
            sub(out, 10, encodeShopBuffList(entries));
        });
    }

    public static byte[] encodeShopMiracleList(List<RogueProgress.ShopEntry> entries) {
        return encode(out -> {
            for (var e : entries) {
                sub(out, 1, encode(item -> {
                    sub(item, 2, costList(31, e.cost));
                    item.writeUInt32(9, e.id);
                    if (e.bought) item.writeBool(12, true);
                }));
            }
        });
    }

    public static byte[] encodeGetShopMiracleInfoRsp(int retcode, List<RogueProgress.ShopEntry> entries) {
        return encode(out -> {
            sub(out, 1, encodeShopMiracleList(entries));
            sub(out, 2, costList(31, 50));
            if (retcode != 0) out.writeUInt32(14, retcode);
        });
    }

    public static byte[] encodeBuyShopMiracleRsp(int retcode, List<RogueProgress.ShopEntry> entries) {
        return encode(out -> {
            sub(out, 5, encodeShopMiracleList(entries));
            if (retcode != 0) out.writeUInt32(10, retcode);
        });
    }

    public static byte[] encodeShopFormulaList(List<RogueProgress.ShopEntry> entries) {
        return encode(out -> {
            for (var e : entries) {
                sub(out, 3, encode(item -> {
                    if (e.bought) item.writeBool(2, true);
                    sub(item, 4, costList(31, e.cost));
                    item.writeUInt32(9, e.id);
                }));
            }
        });
    }

    public static byte[] encodeGetShopFormulaInfoRsp(int retcode, int refreshCount, int maxRefresh, List<RogueProgress.ShopEntry> entries) {
        return encode(out -> {
            sub(out, 3, encodeShopFormulaList(entries));
            if (retcode != 0) out.writeUInt32(4, retcode);
            sub(out, 5, costList(31, 50));
            out.writeInt32(10, refreshCount);
            out.writeInt32(15, maxRefresh);
        });
    }

    // ---- Gamble (5640/5649, 5689/5627) ----
    public static int decodeUint32Field(byte[] data, int fieldNum) throws IOException {
        var in = ProtoSource.newInstance(data);
        int val = 0;
        while (true) {
            int tag = in.readTag();
            if (tag == 0) return val;
            if ((tag >>> 3) == fieldNum) val = in.readUInt32(); else in.skipField(tag);
        }
    }

    private static byte[] encodeGambleInfo(int useCount, int maxUses, int cost) {
        return encode(g -> {
            g.writeUInt32(1, useCount);
            g.writeBool(2, useCount < maxUses);
            g.writeUInt32(6, maxUses);
            sub(g, 10, costList(31, cost));
            g.writeUInt32(12, useCount);
            g.writeUInt32(13, Math.max(0, maxUses - useCount));
        });
    }

    public static byte[] encodeGetGambleInfoRsp(int retcode, int useCount, int maxUses, int cost) {
        return encode(out -> {
            sub(out, 13, encodeGambleInfo(useCount, maxUses, cost));
            if (retcode != 0) out.writeUInt32(14, retcode);
        });
    }

    public static byte[] encodeDoGambleRsp(int retcode, int useCount, int maxUses, int cost, int rewardId) {
        return encode(out -> {
            if (rewardId > 0) out.writeUInt32(5, rewardId);
            if (retcode != 0) out.writeUInt32(9, retcode);
            sub(out, 12, encodeGambleInfo(useCount, maxUses, cost));
            out.writeUInt32(13, useCount);
        });
    }

    // ---- Adventure Room (5654/5696, 5612/5669, 5606/5668, 5619/5675) ----
    public static byte[] encodeAdventureInfo(int roomId, int score, int status) {
        return encode(a -> {
            a.writeUInt32(4, 101001);
            a.writeUInt32(7, score);
            a.writeDouble(8, 30.0);
            a.writeUInt32(13, roomId);
            a.writeUInt32(15, status);
        });
    }

    public static byte[] encodeAdventureRsp(int retField, int infoField, int retcode, int roomId, int score, int status) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(retField, retcode);
            sub(out, infoField, encodeAdventureInfo(roomId, score, status));
        });
    }

    // ---- Workbench of Creation (5629/5699, 5620/5631) ----
    public record WorkbenchHandleReq(int funcId, int propEntityId, byte[] content) {}
    public static WorkbenchHandleReq decodeWorkbenchHandleReq(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int funcId = 0, propId = 0; byte[] content = new byte[0];
        while (true) {
            int tag = in.readTag();
            if (tag == 0) return new WorkbenchHandleReq(funcId, propId, content);
            int f = tag >>> 3;
            if (f == 3) funcId = in.readUInt32();
            else if (f == 4) propId = in.readUInt32();
            else if (f == 7) {
                var buf = us.hebi.quickbuf.RepeatedByte.newEmptyInstance();
                in.readBytes(buf);
                content = buf.toArray();
            } else in.skipField(tag);
        }
    }

    public static byte[] encodeWorkbenchFuncContent(int funcId, int costCoin, Map<Integer, Integer> enhanceBuffCosts) {
        return encode(c -> {
            if (funcId == 1 || funcId == 101) { // Buff Enhance (field 3: OJPMMKIJIFH)
                sub(c, 3, encode(e -> {
                    sub(e, 6, costList(31, costCoin));
                    e.writeUInt32(8, 1);
                    e.writeInt32(12, 10);
                    for (var entry : enhanceBuffCosts.entrySet()) {
                        sub(e, 14, encode(kv -> {
                            kv.writeUInt32(1, entry.getKey());
                            sub(kv, 2, costList(31, entry.getValue()));
                        }));
                    }
                }));
            } else if (funcId == 2 || funcId == 102) { // Buff Reforge/Overwrite (field 5: DCEPBLJKNNE)
                sub(c, 5, encode(e -> {
                    sub(e, 2, costList(31, costCoin));
                    e.writeUInt32(3, 0);
                    e.writeInt32(5, 10);
                }));
            } else if (funcId == 3 || funcId == 103) { // Formula Reforge/Overwrite (field 7: GNFDPONFLJD)
                sub(c, 7, encode(e -> {
                    sub(e, 3, costList(31, costCoin));
                    e.writeInt32(8, 10);
                    e.writeUInt32(12, 0);
                }));
            } else { // Curio Reforge / General (field 8: BJBIFIMJDOL)
                sub(c, 8, encode(e -> {
                    e.writeInt32(3, 10);
                    sub(e, 6, costList(31, costCoin));
                    e.writeUInt32(15, 0);
                }));
            }
        });
    }

    public static byte[] encodeWorkbenchGetInfoRsp(int retcode, Map<Integer, byte[]> funcs) {
        return encode(out -> {
            for (var e : funcs.entrySet()) {
                sub(out, 1, encode(kv -> {
                    kv.writeUInt32(1, e.getKey());
                    sub(kv, 2, e.getValue());
                }));
            }
            if (retcode != 0) out.writeUInt32(5, retcode);
        });
    }

    public static byte[] encodeWorkbenchHandleRsp(int retcode, int funcId, byte[] content) {
        return encode(out -> {
            out.writeUInt32(9, funcId);
            if (content != null && content.length > 0) sub(out, 11, content);
            if (retcode != 0) out.writeUInt32(15, retcode);
        });
    }
}
