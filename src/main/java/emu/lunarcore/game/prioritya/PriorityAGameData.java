package emu.lunarcore.game.prioritya;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import emu.lunarcore.LunarCore;

/**
 * Loads primary 4.7.52 ExcelOutput tables for Priority A systems (v70):
 * TalkReward (66), ChallengeRaid (8), ActivityRaidCollection (66), RaidConfig (330),
 * TrainVisitorConfig (39), RollShopConfig (3), RollShopReward (32), MazePuzzleWolfBro (17),
 * BattlePassLevel (140), PlayerPersonalCard (7), EmojiConfig (361).
 */
public final class PriorityAGameData {
    public record TalkRewardEntry(int id, int rewardId) {}
    public record ChallengeRaidEntry(int challengeId, int scoringGroupId) {}
    public record RaidCollectionEntry(int collectionId, int raidId, int subMissionId) {}
    public record TrainVisitorEntry(int visitorId, int avatarId, int missionId) {}
    public record RollShopEntry(int rollShopId, int costItemId, int costItemNum, List<Integer> rewardGroupIds) {}
    public record BpLevelEntry(int groupId, int level, int freeReward, int premiumReward1, int premiumReward2, int premiumOptional) {}

    public record Snapshot(
            Map<Integer, TalkRewardEntry> talkRewards,
            Map<Integer, ChallengeRaidEntry> challengeRaids,
            Map<Integer, RaidCollectionEntry> raidCollections,
            Set<Integer> validRaidIds,
            Map<Integer, TrainVisitorEntry> trainVisitors,
            Map<Integer, RollShopEntry> rollShops,
            Map<Integer, List<Integer>> rollShopRewardsByGroup,
            Set<Integer> validWolfBroGroupIds,
            Map<Integer, BpLevelEntry> bpLevelsGroup1,
            Set<Integer> validPersonalCardIds,
            Set<Integer> validEmojiIds,
            Set<Integer> validHeadFrameIds,
            Set<Integer> validPhoneCaseIds,
            Set<Integer> validBadgeIds,
            Set<Integer> validPlayerOutfitItemIds
    ) {}

    private static volatile Snapshot cache;

    private PriorityAGameData() {}

    public static Snapshot get() {
        var c = cache;
        if (c != null) return c;
        synchronized (PriorityAGameData.class) {
            if (cache == null) cache = load();
            return cache;
        }
    }

    private static List<JsonObject> readRows(String fileName) {
        List<JsonObject> rows = new ArrayList<>();
        Path path = Path.of(LunarCore.getConfig().getResourceDir(), "ExcelOutput", fileName);
        if (!Files.isRegularFile(path)) return rows;
        try {
            JsonElement root = JsonParser.parseString(Files.readString(path));
            if (root.isJsonArray()) {
                for (JsonElement el : root.getAsJsonArray()) {
                    if (el.isJsonObject()) rows.add(el.getAsJsonObject());
                }
            } else if (root.isJsonObject()) {
                for (var entry : root.getAsJsonObject().entrySet()) {
                    if (entry.getValue().isJsonObject()) {
                        JsonObject obj = entry.getValue().getAsJsonObject();
                        boolean nested = false;
                        for (var sub : obj.entrySet()) {
                            if (sub.getValue().isJsonObject()) {
                                JsonObject subObj = sub.getValue().getAsJsonObject();
                                if (subObj.has("Level") || subObj.has("GroupID") || subObj.has("RewardID") || subObj.has("RaidID")) {
                                    rows.add(subObj);
                                    nested = true;
                                }
                            }
                        }
                        if (!nested) rows.add(obj);
                    }
                }
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return rows;
    }

    private static int intField(JsonObject o, String key, int def) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsInt() : def;
    }

    private static Snapshot load() {
        Map<Integer, TalkRewardEntry> talkRewards = new LinkedHashMap<>();
        for (JsonObject o : readRows("TalkReward.json")) {
            int id = intField(o, "ID", 0);
            if (id > 0) talkRewards.put(id, new TalkRewardEntry(id, intField(o, "RewardID", 0)));
        }

        Map<Integer, ChallengeRaidEntry> challengeRaids = new LinkedHashMap<>();
        for (JsonObject o : readRows("ChallengeRaid.json")) {
            int id = intField(o, "ChallengeID", 0);
            if (id > 0) challengeRaids.put(id, new ChallengeRaidEntry(id, intField(o, "ScoringGroupID", 0)));
        }

        Map<Integer, RaidCollectionEntry> raidCollections = new LinkedHashMap<>();
        Set<Integer> validRaidIds = new LinkedHashSet<>();
        for (JsonObject o : readRows("ActivityRaidCollection.json")) {
            int cid = intField(o, "RaidCollectionID", 0);
            int rid = intField(o, "RaidID", 0);
            if (cid > 0) raidCollections.put(cid, new RaidCollectionEntry(cid, rid, intField(o, "SubMissionID", 0)));
            if (rid > 0) validRaidIds.add(rid);
        }
        for (JsonObject o : readRows("RaidConfig.json")) {
            int rid = intField(o, "RaidID", 0);
            if (rid > 0) validRaidIds.add(rid);
        }

        Map<Integer, TrainVisitorEntry> visitors = new LinkedHashMap<>();
        for (JsonObject o : readRows("TrainVisitorConfig.json")) {
            int vid = intField(o, "VisitorID", 0);
            if (vid > 0) visitors.put(vid, new TrainVisitorEntry(vid, intField(o, "AvatarID", 0), intField(o, "MissionID", 0)));
        }

        Map<Integer, RollShopEntry> rollShops = new LinkedHashMap<>();
        for (JsonObject o : readRows("RollShopConfig.json")) {
            int id = intField(o, "RollShopID", 0);
            if (id <= 0) continue;
            List<Integer> groups = new ArrayList<>();
            for (String gk : List.of("T1GroupID", "T2GroupID", "T3GroupID", "T4GroupID", "SecretGroupID")) {
                int gid = intField(o, gk, 0);
                if (gid > 0) groups.add(gid);
            }
            rollShops.put(id, new RollShopEntry(
                    id,
                    intField(o, "CostItemID", 122000),
                    Math.max(1, intField(o, "CostItemNum", 1)),
                    Collections.unmodifiableList(groups)));
        }

        Map<Integer, List<Integer>> rollRewards = new LinkedHashMap<>();
        for (JsonObject o : readRows("RollShopReward.json")) {
            int gid = intField(o, "GroupID", 0);
            int rid = intField(o, "RewardID", 0);
            if (gid > 0 && rid > 0) {
                rollRewards.computeIfAbsent(gid, k -> new ArrayList<>()).add(rid);
            }
        }

        Set<Integer> wolfBroGroups = new LinkedHashSet<>();
        for (JsonObject o : readRows("MazePuzzleWolfBro.json")) {
            int cg = intField(o, "ControlGroupID", 0);
            if (cg > 0) wolfBroGroups.add(cg);
            if (o.has("GroupIDList") && o.get("GroupIDList").isJsonArray()) {
                for (JsonElement el : o.getAsJsonArray("GroupIDList")) {
                    if (el.isJsonPrimitive()) wolfBroGroups.add(el.getAsInt());
                }
            }
        }

        Map<Integer, BpLevelEntry> bpLevels = new LinkedHashMap<>();
        for (JsonObject o : readRows("BattlePassLevel.json")) {
            int gid = intField(o, "GroupID", 1);
            int lv = intField(o, "Level", 0);
            if (lv <= 0) continue;
            // Prefer GroupID 2 (active BP ID 16 in StarRail_4.7.dev client Excel), falling back to GroupID 1 or first available
            if (gid == 2 || (!bpLevels.containsKey(lv)) || (gid == 1 && bpLevels.get(lv).groupId() != 2)) {
                bpLevels.put(lv, new BpLevelEntry(
                        gid, lv,
                        intField(o, "FreeReward", 0),
                        intField(o, "PremiumFixedReward1", 0),
                        intField(o, "PremiumFixedReward2", 0),
                        intField(o, "PremiumOptional", 0)));
            }
        }

        Set<Integer> personalCards = new LinkedHashSet<>();
        for (JsonObject o : readRows("PlayerPersonalCard.json")) {
            int id = intField(o, "ID", 0);
            if (id <= 0) id = intField(o, "PersonalCardID", 0);
            if (id > 0) personalCards.add(id);
        }
        // Fallback known card IDs from ReplaceIconPath if key name differs
        if (personalCards.isEmpty()) {
            for (int id = 253000; id <= 253006; id++) personalCards.add(id);
        }

        Set<Integer> emojis = new LinkedHashSet<>();
        for (JsonObject o : readRows("EmojiConfig.json")) {
            int id = intField(o, "EmojiID", 0);
            if (id > 0) emojis.add(id);
        }

        Set<Integer> headFrames = new LinkedHashSet<>();
        for (JsonObject o : readRows("HeadFrameConfig.json")) {
            int id = intField(o, "ID", 0);
            if (id > 0) headFrames.add(id);
        }
        if (headFrames.isEmpty()) {
            for (int id = 226001; id <= 226004; id++) headFrames.add(id);
        }

        Set<Integer> phoneCases = new LinkedHashSet<>();
        for (JsonObject o : readRows("PhoneCaseConfig.json")) {
            int id = intField(o, "CaseID", 0);
            if (id <= 0) id = intField(o, "ID", 0);
            if (id > 0) phoneCases.add(id);
        }
        if (phoneCases.isEmpty()) {
            phoneCases.add(254000);
            phoneCases.add(254001);
        }

        Set<Integer> badges = new LinkedHashSet<>();
        for (JsonObject o : readRows("BadgeConfig.json")) {
            int id = intField(o, "BadgeID", 0);
            if (id <= 0) id = intField(o, "ID", 0);
            if (id > 0) badges.add(id);
        }

        Set<Integer> outfitItemIds = new LinkedHashSet<>();
        for (JsonObject o : readRows("PlayerOutfitBase.json")) {
            int itemId = intField(o, "ItemID", 0);
            if (itemId > 0) outfitItemIds.add(itemId);
        }

        return new Snapshot(
                Collections.unmodifiableMap(talkRewards),
                Collections.unmodifiableMap(challengeRaids),
                Collections.unmodifiableMap(raidCollections),
                Collections.unmodifiableSet(validRaidIds),
                Collections.unmodifiableMap(visitors),
                Collections.unmodifiableMap(rollShops),
                Collections.unmodifiableMap(rollRewards),
                Collections.unmodifiableSet(wolfBroGroups),
                Collections.unmodifiableMap(bpLevels),
                Collections.unmodifiableSet(personalCards),
                Collections.unmodifiableSet(emojis),
                Collections.unmodifiableSet(headFrames),
                Collections.unmodifiableSet(phoneCases),
                Collections.unmodifiableSet(badges),
                Collections.unmodifiableSet(outfitItemIds));
    }
}
