package emu.lunarcore.game.misc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import emu.lunarcore.LunarCore;

/**
 * Loads primary 4.7.52 ExcelOutput tables for Priority S systems:
 * OptionalRewardQuest, OfferingTypeConfig, OfferingLevelConfig,
 * CityShopConfig, CityShopRewardList, HeartDialScript, HeartDialDialogue, AvatarEnhancedRank.
 */
public final class PrioritySGameData {
    public record OfferingTypeEntry(int id, int itemId, int maxLevel, boolean autoOffer) {}
    public record OfferingLevelEntry(int typeId, int level, int itemCost, int rewardId) {}
    public record CityShopEntry(int shopId, int rewardGroupId, int itemId, int maxLevel) {}
    public record CityShopRewardEntry(int groupId, int level, int itemNeed, int totalItem, int rewardId) {}
    public record HeartDialScriptEntry(int scriptId, String defaultEmotion, List<String> stepList, List<Integer> dialogueIds) {}
    public record HeartDialDialogueEntry(int id, int rewardId, int subMissionId) {}

    public record Snapshot(
            Map<Integer, Integer> optionalQuestGiftItem, // questId -> optionalGiftItemId
            Map<Integer, OfferingTypeEntry> offeringTypes,
            Map<Integer, List<OfferingLevelEntry>> offeringLevelsByType,
            Map<Integer, CityShopEntry> cityShops,
            Map<Integer, Map<Integer, CityShopRewardEntry>> cityShopRewardsByGroup,
            Map<Integer, HeartDialScriptEntry> heartDialScripts,
            Map<Integer, HeartDialDialogueEntry> heartDialDialogues,
            Map<Integer, Set<Integer>> enhancedRanksByAvatar
    ) {}

    private static volatile Snapshot cache;

    private PrioritySGameData() {}

    public static Snapshot get() {
        var c = cache;
        if (c != null) return c;
        synchronized (PrioritySGameData.class) {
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
                        // Handle nested map-of-maps (e.g., OfferingLevelConfig keyed by TypeID -> Level)
                        boolean nested = false;
                        for (var sub : obj.entrySet()) {
                            if (sub.getValue().isJsonObject() && !sub.getKey().equals("Name") && !sub.getKey().startsWith("Comment") && !sub.getKey().startsWith("RankDesc")) {
                                JsonObject subObj = sub.getValue().getAsJsonObject();
                                if (subObj.has("Level") || subObj.has("TypeID") || subObj.has("GroupID")) {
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

    private static boolean boolField(JsonObject o, String key, boolean def) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsBoolean() : def;
    }

    private static String strField(JsonObject o, String key, String def) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : def;
    }

    private static Snapshot load() {
        Map<Integer, Integer> optQuest = new LinkedHashMap<>();
        for (JsonObject o : readRows("OptionalRewardQuest.json")) {
            int qid = intField(o, "QuestID", 0);
            int gift = intField(o, "OptionalGiftItemID", 0);
            if (qid > 0 && gift > 0) optQuest.put(qid, gift);
        }

        Map<Integer, OfferingTypeEntry> offeringTypes = new LinkedHashMap<>();
        for (JsonObject o : readRows("OfferingTypeConfig.json")) {
            int id = intField(o, "ID", 0);
            if (id <= 0) continue;
            offeringTypes.put(id, new OfferingTypeEntry(
                    id,
                    intField(o, "ItemID", 0),
                    intField(o, "MaxLevel", 0),
                    boolField(o, "IsAutoOffer", false)));
        }

        Map<Integer, List<OfferingLevelEntry>> offeringLevels = new LinkedHashMap<>();
        for (JsonObject o : readRows("OfferingLevelConfig.json")) {
            int typeId = intField(o, "TypeID", 0);
            int level = intField(o, "Level", 0);
            if (typeId <= 0 || level <= 0) continue;
            offeringLevels.computeIfAbsent(typeId, k -> new ArrayList<>())
                    .add(new OfferingLevelEntry(typeId, level, intField(o, "ItemCost", 0), intField(o, "RewardID", 0)));
        }
        for (var list : offeringLevels.values()) {
            list.sort(Comparator.comparingInt(OfferingLevelEntry::level));
        }

        Map<Integer, CityShopEntry> cityShops = new LinkedHashMap<>();
        for (JsonObject o : readRows("CityShopConfig.json")) {
            int shopId = intField(o, "ShopID", 0);
            if (shopId <= 0) continue;
            cityShops.put(shopId, new CityShopEntry(
                    shopId,
                    intField(o, "RewardListGroupID", shopId),
                    intField(o, "ItemID", 0),
                    intField(o, "MaxLevel", 0)));
        }

        Map<Integer, Map<Integer, CityShopRewardEntry>> cityRewards = new LinkedHashMap<>();
        for (JsonObject o : readRows("CityShopRewardList.json")) {
            int groupId = intField(o, "GroupID", 0);
            int level = intField(o, "Level", 0);
            if (groupId <= 0 || level <= 0) continue;
            cityRewards.computeIfAbsent(groupId, k -> new LinkedHashMap<>())
                    .put(level, new CityShopRewardEntry(
                            groupId, level,
                            intField(o, "ItemNeed", 0),
                            intField(o, "TotalItem", 0),
                            intField(o, "RewardID", 0)));
        }

        Map<Integer, HeartDialScriptEntry> scripts = new LinkedHashMap<>();
        for (JsonObject o : readRows("HeartDialScript.json")) {
            int scriptId = intField(o, "ScriptID", 0);
            if (scriptId <= 0) continue;
            List<String> steps = new ArrayList<>();
            if (o.has("StepList") && o.get("StepList").isJsonArray()) {
                for (JsonElement el : o.getAsJsonArray("StepList")) {
                    if (el.isJsonPrimitive()) steps.add(el.getAsString());
                }
            }
            List<Integer> dlgs = new ArrayList<>();
            if (o.has("TotalEmoInfoList") && o.get("TotalEmoInfoList").isJsonArray()) {
                for (JsonElement el : o.getAsJsonArray("TotalEmoInfoList")) {
                    if (el.isJsonObject()) {
                        JsonObject eo = el.getAsJsonObject();
                        for (var kv : eo.entrySet()) {
                            if (kv.getValue().isJsonPrimitive() && kv.getValue().getAsJsonPrimitive().isNumber()) {
                                dlgs.add(kv.getValue().getAsInt());
                            }
                        }
                    }
                }
            }
            scripts.put(scriptId, new HeartDialScriptEntry(
                    scriptId,
                    strField(o, "DefaultEmoType", "Peace"),
                    Collections.unmodifiableList(steps),
                    Collections.unmodifiableList(dlgs)));
        }

        Map<Integer, HeartDialDialogueEntry> dialogues = new LinkedHashMap<>();
        for (JsonObject o : readRows("HeartDialDialogue.json")) {
            int id = intField(o, "ID", 0);
            if (id <= 0) continue;
            dialogues.put(id, new HeartDialDialogueEntry(
                    id,
                    intField(o, "RewardID", 0),
                    intField(o, "SubMissionID", 0)));
        }

        Map<Integer, Set<Integer>> enhancedRanks = new LinkedHashMap<>();
        for (JsonObject o : readRows("AvatarEnhancedRank.json")) {
            int avatarId = intField(o, "AvatarID", 0);
            int rankId = intField(o, "RankID", 0);
            if (avatarId > 0 && rankId > 0) {
                enhancedRanks.computeIfAbsent(avatarId, k -> new LinkedHashSet<>()).add(rankId);
            }
        }

        return new Snapshot(
                Collections.unmodifiableMap(optQuest),
                Collections.unmodifiableMap(offeringTypes),
                Collections.unmodifiableMap(offeringLevels),
                Collections.unmodifiableMap(cityShops),
                Collections.unmodifiableMap(cityRewards),
                Collections.unmodifiableMap(scripts),
                Collections.unmodifiableMap(dialogues),
                Collections.unmodifiableMap(enhancedRanks));
    }
}
