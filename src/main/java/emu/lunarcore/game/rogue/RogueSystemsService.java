package emu.lunarcore.game.rogue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import emu.lunarcore.LunarCore;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.inventory.ItemParamMap;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.rogue.tourn.RogueTournInstance;
import emu.lunarcore.game.rogue.tourn.RogueTournProgress;
import emu.lunarcore.proto.ExtraLineupTypeOuterClass.ExtraLineupType;
import emu.lunarcore.proto.rogue4752.RogueProtocol4752.SyncRogueVirtualItemInfoScNotify;
import emu.lunarcore.server.packet.send.PacketSyncLineupNotify;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Unified service for Classic Rogue & Shared RogueCommon systems (Talents, Revive, Aeon, Handbook, Shop, Gamble, Adventure, Workbench). */
public final class RogueSystemsService {
    private RogueSystemsService() {}

    public record TalentDef(int id, int cost, List<Integer> nextIds) {}
    public record HandbookEntry(int id, int rewardId) {}

    private static final class Tables {
        static final Map<Integer, TalentDef> TALENTS = loadTalents();
        static final Map<Integer, Set<Integer>> PREREQS = buildPrereqs(TALENTS);
        static final Map<Integer, HandbookEntry> MIRACLE_HB = loadHandbook("RogueHandbookMiracle.json", "MiracleHandbookID", "MiracleReward");
        static final Map<Integer, HandbookEntry> EVENT_HB = loadHandbook("RogueHandBookEvent.json", "EventHandbookID", "EventReward");

        private static Map<Integer, TalentDef> loadTalents() {
            var map = new TreeMap<Integer, TalentDef>();
            try {
                Path p = Path.of(LunarCore.getConfig().getResourceDir(), "ExcelOutput", "RogueTalent.json");
                if (Files.isRegularFile(p)) {
                    for (var el : JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonArray()) {
                        var o = el.getAsJsonObject();
                        int id = o.get("TalentID").getAsInt();
                        int cost = 50;
                        if (o.has("Cost") && o.getAsJsonArray("Cost").size() > 0) {
                            cost = o.getAsJsonArray("Cost").get(0).getAsJsonObject().get("ItemNum").getAsInt();
                        }
                        var next = new ArrayList<Integer>();
                        if (o.has("NextTalentIDList")) for (var n : o.getAsJsonArray("NextTalentIDList")) next.add(n.getAsInt());
                        map.put(id, new TalentDef(id, cost, List.copyOf(next)));
                    }
                }
            } catch (Exception e) { LunarCore.getLogger().warn("Failed to load RogueTalent.json: {}", e.getMessage()); }
            return Map.copyOf(map);
        }

        private static Map<Integer, Set<Integer>> buildPrereqs(Map<Integer, TalentDef> talents) {
            var req = new HashMap<Integer, Set<Integer>>();
            for (var t : talents.values()) {
                for (int next : t.nextIds) req.computeIfAbsent(next, k -> new HashSet<>()).add(t.id);
            }
            return req;
        }

        private static Map<Integer, HandbookEntry> loadHandbook(String file, String idKey, String rewKey) {
            var map = new TreeMap<Integer, HandbookEntry>();
            try {
                Path p = Path.of(LunarCore.getConfig().getResourceDir(), "ExcelOutput", file);
                if (Files.isRegularFile(p)) {
                    for (var el : JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonArray()) {
                        var o = el.getAsJsonObject();
                        if (o.has(idKey)) map.put(o.get(idKey).getAsInt(), new HandbookEntry(o.get(idKey).getAsInt(), o.has(rewKey) ? o.get(rewKey).getAsInt() : 0));
                    }
                }
            } catch (Exception ignored) {}
            return Map.copyOf(map);
        }
    }

    private static void ensureLists(RogueProgress p) {
        if (p.unlockedTalents == null) p.unlockedTalents = new ArrayList<>();
        if (p.claimedScoreRewards == null) p.claimedScoreRewards = new ArrayList<>();
        if (p.aeonExp == null) p.aeonExp = new HashMap<>();
        if (p.claimedAeonRewards == null) p.claimedAeonRewards = new HashMap<>();
        if (p.finishedAeonDialogues == null) p.finishedAeonDialogues = new ArrayList<>();
        if (p.discoveredBuffs == null) p.discoveredBuffs = new ArrayList<>();
        if (p.discoveredMiracles == null) p.discoveredMiracles = new ArrayList<>();
        if (p.claimedMiracleHandbookRewards == null) p.claimedMiracleHandbookRewards = new ArrayList<>();
        if (p.discoveredEvents == null) p.discoveredEvents = new ArrayList<>();
        if (p.claimedEventHandbookRewards == null) p.claimedEventHandbookRewards = new ArrayList<>();
        if (p.exhibitionIds == null) p.exhibitionIds = new ArrayList<>();
        if (p.collectionIds == null) p.collectionIds = new ArrayList<>();
    }

    // ---- 1. Classic Rogue Talent Tree ----
    private static Map<Integer, Integer> talentStatusMap(RogueProgress p) {
        ensureLists(p);
        var map = new TreeMap<Integer, Integer>();
        for (var t : Tables.TALENTS.values()) {
            if (p.unlockedTalents.contains(t.id)) { map.put(t.id, 3); continue; }
            var reqs = Tables.PREREQS.getOrDefault(t.id, Set.of());
            boolean canUnlock = reqs.isEmpty() || reqs.stream().anyMatch(p.unlockedTalents::contains);
            map.put(t.id, canUnlock ? 2 : 1);
        }
        return map;
    }

    public static byte[] getTalentInfo(Player player) {
        synchronized (player) {
            return NativeRogueSystems4752.encodeGetTalentInfoRsp(0, talentStatusMap(player.getRogueProgress()));
        }
    }

    public static byte[] enableTalent(Player player, int talentId) {
        synchronized (player) {
            var p = player.getRogueProgress();
            ensureLists(p);
            var def = Tables.TALENTS.get(talentId);
            if (def == null || p.unlockedTalents.contains(talentId)) {
                return NativeRogueSystems4752.encodeEnableTalentRsp(1, talentStatusMap(p));
            }
            var reqs = Tables.PREREQS.getOrDefault(talentId, Set.of());
            if (!reqs.isEmpty() && reqs.stream().noneMatch(p.unlockedTalents::contains)) {
                return NativeRogueSystems4752.encodeEnableTalentRsp(1, talentStatusMap(p));
            }
            if (p.abilityPoints < def.cost) {
                var invMat = player.getInventory().getMaterialByItemId(32);
                if (invMat != null && invMat.getCount() >= def.cost) {
                    player.getInventory().removeItem(invMat, def.cost);
                } else {
                    return NativeRogueSystems4752.encodeEnableTalentRsp(1, talentStatusMap(p));
                }
            } else {
                p.abilityPoints -= def.cost;
            }
            p.unlockedTalents.add(talentId);
            player.save();
            return NativeRogueSystems4752.encodeEnableTalentRsp(0, talentStatusMap(p));
        }
    }

    // ---- 2. Classic Rogue Avatar Revive ----
    public static byte[] reviveAvatars(Player player, List<Integer> avatarIds) {
        synchronized (player) {
            var run = player.getRogueManager().run();
            if (run == null || !run.active || player.isInBattle()) return NativeRogueSystems4752.encodeReviveRsp(1);
            int cost = 80;
            if (run.coin < cost) return NativeRogueSystems4752.encodeReviveRsp(1);
            var lineup = player.getLineupManager().getExtraLineupByType(ExtraLineupType.LINEUP_ROGUE_VALUE);
            var targets = avatarIds.isEmpty() ? run.roster : avatarIds;
            boolean revived = false;
            for (int id : targets) {
                var avatar = player.getAvatarById(id);
                if (avatar != null && run.roster.contains(id)) {
                    avatar.setCurrentHp(lineup, 10000);
                    avatar.setCurrentSp(lineup, Math.max(avatar.getCurrentSp(lineup), avatar.getMaxSp() / 2));
                    avatar.save();
                    revived = true;
                }
            }
            if (!revived) return NativeRogueSystems4752.encodeReviveRsp(1);
            run.coin -= cost;
            player.getRogueManager().saveRun();
            player.sendPacket(new PacketSyncLineupNotify(lineup));
            player.sendPacket(NativeRogue4752.packet(1828, SyncRogueVirtualItemInfoScNotify.newInstance().setNIKDPODBIEF(NativeRogue4752.virtualItems(player.getRogueProgress()))));
            return NativeRogueSystems4752.encodeReviveRsp(0);
        }
    }

    // ---- 3. Aeon Info, Level Rewards & Dialogue Finish ----
    private static List<NativeRogueSystems4752.AeonRow> aeonRows(RogueProgress p) {
        ensureLists(p);
        var list = new ArrayList<NativeRogueSystems4752.AeonRow>();
        for (var aeon : RogueGameData.aeons()) {
            int exp = p.aeonExp.getOrDefault(aeon.AeonID, 0);
            int maxLv = 10;
            int lv = Math.min(maxLv, 1 + exp / 100);
            list.add(new NativeRogueSystems4752.AeonRow(aeon.AeonID, lv, maxLv, exp));
        }
        return list;
    }

    public static byte[] getAeonInfo(Player player) {
        synchronized (player) {
            return NativeRogueSystems4752.encodeGetAeonInfoRsp(0, aeonRows(player.getRogueProgress()));
        }
    }

    public static byte[] takeAeonLevelReward(Player player, int aeonId, int level) {
        synchronized (player) {
            var p = player.getRogueProgress(); ensureLists(p);
            var row = aeonRows(p).stream().filter(a -> a.id() == aeonId).findFirst().orElse(null);
            if (row == null || level <= 0 || level > row.level()) return NativeRogueSystems4752.encodeTakeAeonRewardRsp(1, aeonId, level, List.of());
            var claimed = p.claimedAeonRewards.computeIfAbsent(aeonId, k -> new ArrayList<>());
            if (claimed.contains(level)) return NativeRogueSystems4752.encodeTakeAeonRewardRsp(1, aeonId, level, List.of());
            claimed.add(level);
            var map = new ItemParamMap(); map.put(1, 20); map.put(2, 5000); // 20 Stellar Jade + 5000 Credits
            var items = player.getInventory().addItems(map);
            player.save();
            return NativeRogueSystems4752.encodeTakeAeonRewardRsp(0, aeonId, level, items);
        }
    }

    public static byte[] finishAeonDialogue(Player player, int aeonId) {
        synchronized (player) {
            var p = player.getRogueProgress(); ensureLists(p);
            var row = aeonRows(p).stream().filter(a -> a.id() == aeonId).findFirst().orElse(null);
            if (row == null) return NativeRogueSystems4752.encodeFinishAeonDialogueRsp(1, null, List.of());
            List<GameItem> items = List.of();
            if (!p.finishedAeonDialogues.contains(aeonId)) {
                p.finishedAeonDialogues.add(aeonId);
                p.aeonExp.merge(aeonId, 100, Integer::sum);
                var map = new ItemParamMap(); map.put(1, 20);
                items = player.getInventory().addItems(map);
                player.save();
            }
            var updated = aeonRows(p).stream().filter(a -> a.id() == aeonId).findFirst().orElse(row);
            return NativeRogueSystems4752.encodeFinishAeonDialogueRsp(0, updated, items);
        }
    }

    // ---- 4. Handbook & Exhibition ----
    public static byte[] getHandbookData(Player player) {
        synchronized (player) {
            var p = player.getRogueProgress(); ensureLists(p);
            return NativeRogueSystems4752.encodeHandbookDataRsp(0, aeonRows(p), p.claimedAeonRewards,
                p.discoveredBuffs, p.discoveredMiracles, p.claimedMiracleHandbookRewards,
                p.discoveredEvents, p.claimedEventHandbookRewards);
        }
    }

    private static List<GameItem> grantRewardIds(Player player, List<Integer> rewardIds) {
        var map = new ItemParamMap();
        for (int rid : rewardIds) {
            var reward = GameData.getRewardExcelMap().get(rid);
            if (reward != null && reward.getRewards() != null) {
                for (var e : reward.getRewards().int2IntEntrySet()) {
                    if (e.getIntValue() > 0) map.put(e.getIntKey(), Math.addExact(map.get(e.getIntKey()), e.getIntValue()));
                }
            } else {
                map.put(1, Math.addExact(map.get(1), 20)); // fallback 20 Stellar Jade for discovered handbook entry
            }
        }
        return map.isEmpty() ? List.of() : player.getInventory().addItems(map);
    }

    public static byte[] takeMiracleHandbookReward(Player player, List<Integer> ids) {
        synchronized (player) {
            var p = player.getRogueProgress(); ensureLists(p);
            var claimed = new ArrayList<Integer>(); var rids = new ArrayList<Integer>();
            for (int id : new LinkedHashSet<>(ids)) {
                if (p.claimedMiracleHandbookRewards.contains(id)) continue;
                var entry = Tables.MIRACLE_HB.get(id);
                if (entry == null && !p.discoveredMiracles.contains(id)) continue;
                p.claimedMiracleHandbookRewards.add(id);
                claimed.add(id);
                rids.add(entry != null ? entry.rewardId() : 0);
            }
            var items = claimed.isEmpty() ? List.<GameItem>of() : grantRewardIds(player, rids);
            if (!claimed.isEmpty()) player.save();
            return NativeRogueSystems4752.encodeTakeMiracleHandbookRsp(0, claimed, items);
        }
    }

    public static byte[] takeEventHandbookReward(Player player, List<Integer> ids) {
        synchronized (player) {
            var p = player.getRogueProgress(); ensureLists(p);
            var claimed = new ArrayList<Integer>(); var rids = new ArrayList<Integer>();
            for (int id : new LinkedHashSet<>(ids)) {
                if (p.claimedEventHandbookRewards.contains(id)) continue;
                var entry = Tables.EVENT_HB.get(id);
                if (entry == null && !p.discoveredEvents.contains(id)) continue;
                p.claimedEventHandbookRewards.add(id);
                claimed.add(id);
                rids.add(entry != null ? entry.rewardId() : 0);
            }
            var items = claimed.isEmpty() ? List.<GameItem>of() : grantRewardIds(player, rids);
            if (!claimed.isEmpty()) player.save();
            return NativeRogueSystems4752.encodeTakeEventHandbookRsp(0, claimed, items);
        }
    }

    public static byte[] setExhibition(Player player, List<Integer> ids) {
        synchronized (player) {
            var p = player.getRogueProgress(); ensureLists(p);
            p.exhibitionIds = new ArrayList<>(ids);
            player.save();
            return NativeRogueSystems4752.encodeRetcodeOnly(14, 0);
        }
    }

    // ---- 5. Shared Shop (Classic Rogue & Divergent Universe) ----
    private static RogueTournProgress.Run activeDuRun(Player player) {
        var inst = player.getInstance(RogueTournInstance.class);
        return inst != null ? inst.getRun() : null;
    }

    private static List<RogueProgress.ShopEntry> ensureShopBuffs(Player player, boolean refresh) {
        var du = activeDuRun(player);
        var cl = player.getRogueManager().run();
        List<RogueProgress.ShopEntry> list = du != null ? (du.shopBuffs == null ? (du.shopBuffs = new ArrayList<>()) : du.shopBuffs)
            : (cl != null ? (cl.shopBuffs == null ? (cl.shopBuffs = new ArrayList<>()) : cl.shopBuffs) : null);
        if (list == null) return List.of();
        if (refresh || list.isEmpty()) {
            if (refresh) {
                int coin = du != null ? du.coin : cl.coin;
                if (coin < 50) return list;
                if (du != null) { du.coin -= 50; du.shopRefreshCount++; } else { cl.coin -= 50; cl.shopRefreshCount++; }
            }
            list.clear();
            var pool = du != null ? player.getRogueTournManager().availableShopBuffIds() : RogueGameData.pool(100005).stream().map(b -> b.MazeBuffID).distinct().toList();
            var shuffled = new ArrayList<>(pool);
            Collections.shuffle(shuffled);
            for (int i = 0; i < Math.min(5, shuffled.size()); i++) {
                var e = new RogueProgress.ShopEntry(); e.id = shuffled.get(i); e.level = 1; e.cost = 100; list.add(e);
            }
            player.save();
        }
        return list;
    }

    public static byte[] getShopBuffInfo(Player player, boolean refresh) {
        synchronized (player) {
            var list = ensureShopBuffs(player, refresh);
            var du = activeDuRun(player); var cl = player.getRogueManager().run();
            int used = du != null ? du.shopRefreshCount : (cl != null ? cl.shopRefreshCount : 0);
            return NativeRogueSystems4752.encodeGetShopBuffInfoRsp(list.isEmpty() ? 1 : 0, used, 3, list);
        }
    }

    public static byte[] buyShopBuff(Player player, List<Integer> buffIds) {
        synchronized (player) {
            var du = activeDuRun(player); var cl = player.getRogueManager().run();
            var list = ensureShopBuffs(player, false);
            if (list.isEmpty() || buffIds.isEmpty()) return NativeRogueSystems4752.encodeBuyShopBuffRsp(1, list);
            for (int bid : buffIds) {
                var entry = list.stream().filter(x -> x.id == bid && !x.bought).findFirst().orElse(null);
                if (entry == null) continue;
                int coin = du != null ? du.coin : cl.coin;
                if (coin < entry.cost) return NativeRogueSystems4752.encodeBuyShopBuffRsp(1, list);
                if (du != null) {
                    du.coin -= entry.cost;
                    if (du.buffs.stream().noneMatch(b -> b.id == bid)) { var b = new RogueTournProgress.Buff(); b.id = bid; b.level = entry.level; du.buffs.add(b); }
                } else {
                    cl.coin -= entry.cost;
                    if (cl.blessings.stream().noneMatch(b -> b.id == bid)) cl.blessings.add(new RogueProgress.Blessing(bid, entry.level));
                    if (player.getRogueProgress().discoveredBuffs != null && !player.getRogueProgress().discoveredBuffs.contains(bid)) player.getRogueProgress().discoveredBuffs.add(bid);
                }
                entry.bought = true;
            }
            player.save();
            if (cl != null) player.sendPacket(NativeRogue4752.packet(1828, SyncRogueVirtualItemInfoScNotify.newInstance().setNIKDPODBIEF(NativeRogue4752.virtualItems(player.getRogueProgress()))));
            return NativeRogueSystems4752.encodeBuyShopBuffRsp(0, list);
        }
    }

    private static List<RogueProgress.ShopEntry> ensureShopMiracles(Player player, boolean refresh) {
        var du = activeDuRun(player); var cl = player.getRogueManager().run();
        List<RogueProgress.ShopEntry> list = du != null ? (du.shopMiracles == null ? (du.shopMiracles = new ArrayList<>()) : du.shopMiracles)
            : (cl != null ? (cl.shopMiracles == null ? (cl.shopMiracles = new ArrayList<>()) : cl.shopMiracles) : null);
        if (list == null) return List.of();
        if (refresh || list.isEmpty()) {
            if (refresh) {
                int coin = du != null ? du.coin : cl.coin;
                if (coin < 50) return list;
                if (du != null) du.coin -= 50; else cl.coin -= 50;
            }
            list.clear();
            var pool = new ArrayList<>(du != null ? player.getRogueTournManager().availableCurioIds() : RogueCurios.allMiracleIds());
            Collections.shuffle(pool);
            for (int i = 0; i < Math.min(4, pool.size()); i++) {
                var e = new RogueProgress.ShopEntry(); e.id = pool.get(i); e.level = 1; e.cost = 120; list.add(e);
            }
            player.save();
        }
        return list;
    }

    public static byte[] getShopMiracleInfo(Player player, boolean refresh) {
        synchronized (player) {
            var list = ensureShopMiracles(player, refresh);
            return NativeRogueSystems4752.encodeGetShopMiracleInfoRsp(list.isEmpty() ? 1 : 0, list);
        }
    }

    public static byte[] buyShopMiracle(Player player, List<Integer> miracleIds) {
        synchronized (player) {
            var du = activeDuRun(player); var cl = player.getRogueManager().run();
            var list = ensureShopMiracles(player, false);
            if (list.isEmpty() || miracleIds.isEmpty()) return NativeRogueSystems4752.encodeBuyShopMiracleRsp(1, list);
            for (int mid : miracleIds) {
                var entry = list.stream().filter(x -> x.id == mid && !x.bought).findFirst().orElse(null);
                if (entry == null) continue;
                int coin = du != null ? du.coin : cl.coin;
                if (coin < entry.cost) return NativeRogueSystems4752.encodeBuyShopMiracleRsp(1, list);
                if (du != null) {
                    du.coin -= entry.cost;
                    if (du.miracles == null) du.miracles = new ArrayList<>();
                    if (!du.miracles.contains(mid)) du.miracles.add(mid);
                } else {
                    cl.coin -= entry.cost;
                    RogueCurios.grantDirect(cl.curios, mid);
                    if (player.getRogueProgress().discoveredMiracles != null && !player.getRogueProgress().discoveredMiracles.contains(mid)) player.getRogueProgress().discoveredMiracles.add(mid);
                }
                entry.bought = true;
            }
            player.save();
            if (cl != null) player.sendPacket(NativeRogue4752.packet(1828, SyncRogueVirtualItemInfoScNotify.newInstance().setNIKDPODBIEF(NativeRogue4752.virtualItems(player.getRogueProgress()))));
            return NativeRogueSystems4752.encodeBuyShopMiracleRsp(0, list);
        }
    }

    public static byte[] getShopFormulaInfo(Player player, boolean refresh) {
        synchronized (player) {
            var du = activeDuRun(player);
            if (du == null) return NativeRogueSystems4752.encodeGetShopFormulaInfoRsp(0, 0, 3, List.of());
            if (du.shopFormulas == null) du.shopFormulas = new ArrayList<>();
            if (refresh || du.shopFormulas.isEmpty()) {
                du.shopFormulas.clear();
                var ids = new ArrayList<>(player.getRogueTournManager().availableFormulaIds());
                Collections.shuffle(ids);
                for (int i = 0; i < Math.min(3, ids.size()); i++) {
                    var e = new RogueProgress.ShopEntry(); e.id = ids.get(i); e.cost = 150; du.shopFormulas.add(e);
                }
                player.save();
            }
            return NativeRogueSystems4752.encodeGetShopFormulaInfoRsp(0, du.shopRefreshCount, 3, du.shopFormulas);
        }
    }

    // ---- 6. Gamble Machine (Classic & DU) ----
    public static byte[] getGambleInfo(Player player) {
        synchronized (player) {
            var du = activeDuRun(player); var cl = player.getRogueManager().run();
            int uses = du != null ? du.gambleUses : (cl != null ? cl.gambleUses : 0);
            return NativeRogueSystems4752.encodeGetGambleInfoRsp(0, uses, 3, 50);
        }
    }

    public static byte[] doGamble(Player player) {
        synchronized (player) {
            var du = activeDuRun(player); var cl = player.getRogueManager().run();
            if (du == null && cl == null) return NativeRogueSystems4752.encodeDoGambleRsp(1, 0, 3, 50, 0);
            int uses = du != null ? du.gambleUses : cl.gambleUses;
            int coin = du != null ? du.coin : cl.coin;
            if (uses >= 3 || coin < 50) return NativeRogueSystems4752.encodeDoGambleRsp(1, uses, 3, 50, 0);
            int roll = java.util.concurrent.ThreadLocalRandom.current().nextInt(100);
            int rewardCoin = roll < 25 ? 150 : (roll < 65 ? 80 : 0);
            if (du != null) { du.coin = du.coin - 50 + rewardCoin; du.gambleUses++; uses = du.gambleUses; }
            else { cl.coin = cl.coin - 50 + rewardCoin; cl.gambleUses++; uses = cl.gambleUses; }
            player.save();
            if (cl != null) player.sendPacket(NativeRogue4752.packet(1828, SyncRogueVirtualItemInfoScNotify.newInstance().setNIKDPODBIEF(NativeRogue4752.virtualItems(player.getRogueProgress()))));
            return NativeRogueSystems4752.encodeDoGambleRsp(0, uses, 3, 50, rewardCoin > 0 ? 1 : 2);
        }
    }

    // ---- 7. Adventure Room (Classic & DU) ----
    public static byte[] prepareAdventureRoom(Player player) {
        synchronized (player) {
            var du = activeDuRun(player); var cl = player.getRogueManager().run();
            int roomId = du != null && du.room() != null ? du.room().roomId : (cl != null && cl.currentRoom() != null ? cl.currentRoom().roomId : 1000006);
            if (du != null) { du.adventureRoomId = roomId; du.adventureScore = 0; du.adventureStatus = 1; }
            else if (cl != null) { cl.adventureRoomId = roomId; cl.adventureScore = 0; cl.adventureStatus = 1; }
            player.save();
            return NativeRogueSystems4752.encodeAdventureRsp(1, 11, 0, roomId, 0, 1);
        }
    }

    public static byte[] getAdventureRoomInfo(Player player) {
        synchronized (player) {
            var du = activeDuRun(player); var cl = player.getRogueManager().run();
            int roomId = du != null ? du.adventureRoomId : (cl != null ? cl.adventureRoomId : 0);
            int score = du != null ? du.adventureScore : (cl != null ? cl.adventureScore : 0);
            int status = du != null ? du.adventureStatus : (cl != null ? cl.adventureStatus : 0);
            return NativeRogueSystems4752.encodeAdventureRsp(1, 9, 0, roomId, score, status);
        }
    }

    public static byte[] updateAdventureScore(Player player, int score) {
        synchronized (player) {
            var du = activeDuRun(player); var cl = player.getRogueManager().run();
            int roomId = 0;
            if (du != null) { du.adventureScore = Math.max(du.adventureScore, score); roomId = du.adventureRoomId; }
            else if (cl != null) { cl.adventureScore = Math.max(cl.adventureScore, score); roomId = cl.adventureRoomId; }
            player.save();
            return NativeRogueSystems4752.encodeAdventureRsp(10, 1, 0, roomId, score, 1);
        }
    }

    public static byte[] stopAdventureRoom(Player player) {
        synchronized (player) {
            var du = activeDuRun(player); var cl = player.getRogueManager().run();
            int roomId = 0, score = 0;
            if (du != null) {
                du.adventureStatus = 2; roomId = du.adventureRoomId; score = du.adventureScore;
                du.coin = Math.addExact(du.coin, 80 + Math.min(200, score * 10));
                if (du.room() != null) du.room().status = 3;
                player.save();
                if (player.getScene() != null) emu.lunarcore.game.rogue.tourn.RogueTournEntityLoader.openDoors(player.getScene());
            } else if (cl != null) {
                cl.adventureStatus = 2; roomId = cl.adventureRoomId; score = cl.adventureScore;
                cl.coin = Math.addExact(cl.coin, 80 + Math.min(200, score * 10));
                if (cl.currentRoom() != null) cl.currentRoom().cleared = true;
                player.save();
                player.getRogueManager().refreshDoors();
            }
            return NativeRogueSystems4752.encodeAdventureRsp(11, 15, 0, roomId, score, 2);
        }
    }

    // ---- 8. Workbench of Creation (Classic & DU) ----
    public static byte[] getWorkbenchInfo(Player player) {
        synchronized (player) {
            var du = activeDuRun(player); var cl = player.getRogueManager().run();
            var enhanceCosts = new TreeMap<Integer, Integer>();
            if (du != null) { for (var b : du.buffs) if (b.level < 2) enhanceCosts.put(b.id, 100); }
            else if (cl != null) { for (var b : cl.blessings) if (b.level < 2) enhanceCosts.put(b.id, 100); }
            var funcs = new TreeMap<Integer, byte[]>();
            funcs.put(1, NativeRogueSystems4752.encodeWorkbenchFuncContent(1, 100, enhanceCosts));
            funcs.put(2, NativeRogueSystems4752.encodeWorkbenchFuncContent(2, 60, Map.of()));
            funcs.put(3, NativeRogueSystems4752.encodeWorkbenchFuncContent(3, 80, Map.of()));
            funcs.put(4, NativeRogueSystems4752.encodeWorkbenchFuncContent(4, 80, Map.of()));
            return NativeRogueSystems4752.encodeWorkbenchGetInfoRsp(0, funcs);
        }
    }

    public static byte[] handleWorkbenchFunc(Player player, NativeRogueSystems4752.WorkbenchHandleReq req) {
        synchronized (player) {
            var du = activeDuRun(player); var cl = player.getRogueManager().run();
            if (du == null && cl == null) return NativeRogueSystems4752.encodeWorkbenchHandleRsp(1, req.funcId(), new byte[0]);
            int func = req.funcId();
            int cost = (func == 1 || func == 101) ? 100 : (func == 2 || func == 102 ? 60 : 80);
            int coin = du != null ? du.coin : cl.coin;
            if (coin < cost) return NativeRogueSystems4752.encodeWorkbenchHandleRsp(1, func, new byte[0]);
            if (func == 1 || func == 101) {
                // Enhance first unenhanced blessing
                boolean enhanced = false;
                if (du != null) {
                    for (var b : du.buffs) if (b.level < 2) { b.level = 2; du.coin -= cost; enhanced = true; break; }
                } else {
                    for (var b : cl.blessings) if (b.level < 2) { b.level = 2; cl.coin -= cost; enhanced = true; break; }
                }
                if (!enhanced) return NativeRogueSystems4752.encodeWorkbenchHandleRsp(1, func, new byte[0]);
            } else if (func == 2 || func == 102) {
                // Overwrite/reforge last blessing to another unowned blessing
                if (du != null && !du.buffs.isEmpty()) {
                    var pool = player.getRogueTournManager().availableShopBuffIds().stream().filter(id -> du.buffs.stream().noneMatch(b -> b.id == id)).toList();
                    if (pool.isEmpty()) return NativeRogueSystems4752.encodeWorkbenchHandleRsp(1, func, new byte[0]);
                    du.buffs.get(du.buffs.size() - 1).id = pool.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(pool.size()));
                    du.coin -= cost;
                } else if (cl != null && !cl.blessings.isEmpty()) {
                    var pool = RogueGameData.pool(100005).stream().map(b -> b.MazeBuffID).filter(id -> cl.blessings.stream().noneMatch(b -> b.id == id)).distinct().toList();
                    if (pool.isEmpty()) return NativeRogueSystems4752.encodeWorkbenchHandleRsp(1, func, new byte[0]);
                    cl.blessings.get(cl.blessings.size() - 1).id = pool.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(pool.size()));
                    cl.coin -= cost;
                } else return NativeRogueSystems4752.encodeWorkbenchHandleRsp(1, func, new byte[0]);
            } else if (func == 3 || func == 103) {
                // Overwrite DU Equation
                if (du == null || du.formulas.isEmpty()) return NativeRogueSystems4752.encodeWorkbenchHandleRsp(1, func, new byte[0]);
                var pool = player.getRogueTournManager().availableFormulaIds().stream().filter(id -> du.formulas.stream().noneMatch(f -> f.id == id)).toList();
                if (pool.isEmpty()) return NativeRogueSystems4752.encodeWorkbenchHandleRsp(1, func, new byte[0]);
                int nextId = pool.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(pool.size()));
                var nextFormula = player.getRogueTournManager().formulaDef(nextId);
                if (nextFormula != null) {
                    var target = du.formulas.get(du.formulas.size() - 1);
                    target.id = nextFormula.id(); target.mazeBuffId = nextFormula.mazeBuffId();
                    du.coin -= cost;
                }
            } else {
                // Curio forge: grant a new unowned curio
                if (du != null) {
                    if (du.miracles == null) du.miracles = new ArrayList<>();
                    var pool = player.getRogueTournManager().availableCurioIds().stream().filter(id -> !du.miracles.contains(id)).toList();
                    if (pool.isEmpty()) return NativeRogueSystems4752.encodeWorkbenchHandleRsp(1, func, new byte[0]);
                    du.miracles.add(pool.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(pool.size())));
                    du.coin -= cost;
                } else {
                    var pool = RogueCurios.allMiracleIds().stream().filter(id -> cl.curios.stream().noneMatch(c -> c.id == id)).toList();
                    if (pool.isEmpty()) return NativeRogueSystems4752.encodeWorkbenchHandleRsp(1, func, new byte[0]);
                    RogueCurios.grantDirect(cl.curios, pool.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(pool.size())));
                    cl.coin -= cost;
                }
            }
            player.save();
            var enhanceCosts = new TreeMap<Integer, Integer>();
            if (du != null) { for (var b : du.buffs) if (b.level < 2) enhanceCosts.put(b.id, 100); }
            else { for (var b : cl.blessings) if (b.level < 2) enhanceCosts.put(b.id, 100); }
            return NativeRogueSystems4752.encodeWorkbenchHandleRsp(0, func, NativeRogueSystems4752.encodeWorkbenchFuncContent(func, cost, enhanceCosts));
        }
    }
}
