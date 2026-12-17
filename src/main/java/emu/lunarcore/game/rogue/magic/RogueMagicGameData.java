package emu.lunarcore.game.rogue.magic;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import emu.lunarcore.LunarCore;
import emu.lunarcore.data.common.ItemParam;

/**
 * Loads primary 4.7.52 ExcelOutput tables for Simulated Universe: Unknowable Domain (RogueMagic):
 * RogueMagicArea.json (13), RogueMagicScepter.json (72), RogueMagicUnit.json (277), RogueMagicTalent.json (25).
 */
public final class RogueMagicGameData {
    public record AreaEntry(int areaId, int firstRewardId, boolean isHard, List<Integer> layerIds, List<Integer> difficultyIds) {}
    public record ScepterEntry(int scepterId, int level, int maxSlots, int buffId, String styleType) {}
    public record UnitEntry(int unitId, int level, String unitType, int buffId) {}
    public record TalentEntry(int talentId, int level, List<ItemParam> costs) {}

    public record Snapshot(
            Map<Integer, AreaEntry> areas,
            Map<Integer, Map<Integer, ScepterEntry>> sceptersByIdAndLevel,
            Map<Integer, Map<Integer, UnitEntry>> unitsByIdAndLevel,
            Map<Integer, TalentEntry> talents
    ) {
        public ScepterEntry getScepter(int id, int level) {
            var m = sceptersByIdAndLevel.get(id);
            if (m == null || m.isEmpty()) return null;
            return m.getOrDefault(level, m.values().iterator().next());
        }

        public UnitEntry getUnit(int id, int level) {
            var m = unitsByIdAndLevel.get(id);
            if (m == null || m.isEmpty()) return null;
            return m.getOrDefault(level, m.values().iterator().next());
        }

        public int defaultStarterScepterId() {
            return sceptersByIdAndLevel.isEmpty() ? 2001 : sceptersByIdAndLevel.keySet().iterator().next();
        }

        public List<Integer> defaultStarterUnitIds() {
            List<Integer> ids = new ArrayList<>();
            for (int uid : unitsByIdAndLevel.keySet()) {
                ids.add(uid);
                if (ids.size() >= 3) break;
            }
            if (ids.isEmpty()) ids.addAll(List.of(4001, 4002, 4003));
            return ids;
        }
    }

    private static volatile Snapshot cache;

    private RogueMagicGameData() {}

    public static Snapshot get() {
        var c = cache;
        if (c != null) return c;
        synchronized (RogueMagicGameData.class) {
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
                                if (subObj.has("ScepterID") || subObj.has("MagicUnitID") || subObj.has("AreaID") || subObj.has("TalentID")) {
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
        Map<Integer, AreaEntry> areas = new LinkedHashMap<>();
        for (JsonObject o : readRows("RogueMagicArea.json")) {
            int areaId = intField(o, "AreaID", 0);
            if (areaId <= 0) continue;
            List<Integer> layers = new ArrayList<>();
            if (o.has("LayerIDList") && o.get("LayerIDList").isJsonArray()) {
                for (JsonElement el : o.getAsJsonArray("LayerIDList")) {
                    if (el.isJsonPrimitive()) layers.add(el.getAsInt());
                }
            }
            if (layers.isEmpty()) layers.add(areaId);
            List<Integer> diffs = new ArrayList<>();
            if (o.has("DifficultyIDList") && o.get("DifficultyIDList").isJsonArray()) {
                for (JsonElement el : o.getAsJsonArray("DifficultyIDList")) {
                    if (el.isJsonPrimitive()) diffs.add(el.getAsInt());
                }
            }
            areas.put(areaId, new AreaEntry(
                    areaId,
                    intField(o, "FirstReward", 0),
                    boolField(o, "IsHard", false),
                    Collections.unmodifiableList(layers),
                    Collections.unmodifiableList(diffs)));
        }

        Map<Integer, Map<Integer, ScepterEntry>> scepters = new LinkedHashMap<>();
        for (JsonObject o : readRows("RogueMagicScepter.json")) {
            int id = intField(o, "ScepterID", 0);
            int lv = Math.max(1, intField(o, "ScepterLevel", 1));
            if (id <= 0) continue;
            int slots = 4;
            if (o.has("TrenchCount") && o.get("TrenchCount").isJsonObject()) {
                JsonObject tc = o.getAsJsonObject("TrenchCount");
                int sum = 0;
                for (var e : tc.entrySet()) {
                    if (e.getValue().isJsonPrimitive()) sum += Math.max(0, e.getValue().getAsInt());
                }
                if (sum > 0) slots = sum;
            }
            scepters.computeIfAbsent(id, k -> new LinkedHashMap<>())
                    .put(lv, new ScepterEntry(id, lv, slots, intField(o, "StaffMazeBuffID", 0), strField(o, "StyleType", "")));
        }

        Map<Integer, Map<Integer, UnitEntry>> units = new LinkedHashMap<>();
        for (JsonObject o : readRows("RogueMagicUnit.json")) {
            int id = intField(o, "MagicUnitID", 0);
            int lv = Math.max(1, intField(o, "MagicUnitLevel", 1));
            if (id <= 0) continue;
            units.computeIfAbsent(id, k -> new LinkedHashMap<>())
                    .put(lv, new UnitEntry(id, lv, strField(o, "MagicUnitType", "Active"), intField(o, "MagicUnitMazeBuffID", 0)));
        }

        Map<Integer, TalentEntry> talents = new LinkedHashMap<>();
        for (JsonObject o : readRows("RogueMagicTalent.json")) {
            int id = intField(o, "TalentID", 0);
            if (id <= 0) continue;
            List<ItemParam> costs = new ArrayList<>();
            if (o.has("Cost") && o.get("Cost").isJsonArray()) {
                for (JsonElement el : o.getAsJsonArray("Cost")) {
                    if (el.isJsonObject()) {
                        JsonObject co = el.getAsJsonObject();
                        int itemId = intField(co, "ItemID", 0);
                        int num = intField(co, "ItemNum", 0);
                        if (itemId > 0 && num > 0) costs.add(new ItemParam(itemId, num));
                    }
                }
            }
            talents.put(id, new TalentEntry(id, intField(o, "Level", 1), Collections.unmodifiableList(costs)));
        }

        return new Snapshot(
                Collections.unmodifiableMap(areas),
                Collections.unmodifiableMap(scepters),
                Collections.unmodifiableMap(units),
                Collections.unmodifiableMap(talents));
    }
}
