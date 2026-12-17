package emu.lunarcore.game.misc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import emu.lunarcore.LunarCore;

/** Loads primary 4.7.52 ExpeditionData.json (22 Assignments / 依頼). */
public final class ExpeditionGameData {
    public record Entry(int id, int groupId, int rewardItemId, int perHourCount) {}

    private static volatile Map<Integer, Entry> cache;

    private ExpeditionGameData() {}

    public static Map<Integer, Entry> getAll() {
        var c = cache;
        if (c != null) return c;
        synchronized (ExpeditionGameData.class) {
            if (cache == null) cache = load();
            return cache;
        }
    }

    public static Entry get(int id) {
        return getAll().get(id);
    }

    private static Map<Integer, Entry> load() {
        Map<Integer, Entry> map = new LinkedHashMap<>();
        Path path = Path.of(LunarCore.getConfig().getResourceDir(), "ExcelOutput", "ExpeditionData.json");
        if (!Files.isRegularFile(path)) return Collections.unmodifiableMap(map);
        try {
            JsonElement root = JsonParser.parseString(Files.readString(path));
            if (root.isJsonArray()) {
                for (JsonElement el : root.getAsJsonArray()) {
                    if (el.isJsonObject()) parseRow(el.getAsJsonObject(), map);
                }
            }
        } catch (IOException ignored) {
        }
        return Collections.unmodifiableMap(map);
    }

    private static void parseRow(JsonObject o, Map<Integer, Entry> map) {
        int id = o.has("ExpeditionID") ? o.get("ExpeditionID").getAsInt() : 0;
        if (id <= 0) return;
        int groupId = o.has("GroupID") ? o.get("GroupID").getAsInt() : 1;
        int itemId = 2; // Credit fallback
        if (o.has("DisplayItemList") && o.get("DisplayItemList").isJsonArray() && !o.getAsJsonArray("DisplayItemList").isEmpty()) {
            var first = o.getAsJsonArray("DisplayItemList").get(0).getAsJsonObject();
            if (first.has("ItemID")) itemId = first.get("ItemID").getAsInt();
        }
        // Spec Chapter 9 §3.2 exact hourly rates: Credit=1000/h, Aether(221)=1/h, CharacterEXP/Materials/Synth=2/h
        int rate = (itemId == 2) ? 1000 : ((itemId == 221) ? 1 : 2);
        map.put(id, new Entry(id, groupId, itemId, rate));
    }
}
