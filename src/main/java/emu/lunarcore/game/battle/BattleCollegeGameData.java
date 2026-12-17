package emu.lunarcore.game.battle;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import emu.lunarcore.LunarCore;

/** Loads primary 4.7.52 BattleCollegeConfig.json for combat training stages. */
public final class BattleCollegeGameData {
    public record CollegeEntry(int id, int stageId, int rewardId, int tutorialId, List<Integer> trialAvatarIds, List<Integer> aimIds) {}

    private static volatile Map<Integer, CollegeEntry> entries;

    private BattleCollegeGameData() {}

    public static Map<Integer, CollegeEntry> getEntries() {
        var cached = entries;
        if (cached != null) return cached;
        synchronized (BattleCollegeGameData.class) {
            if (entries == null) entries = load();
            return entries;
        }
    }

    public static CollegeEntry get(int id) {
        return getEntries().get(id);
    }

    private static Map<Integer, CollegeEntry> load() {
        Map<Integer, CollegeEntry> map = new LinkedHashMap<>();
        Path path = Path.of(LunarCore.getConfig().getResourceDir(), "ExcelOutput", "BattleCollegeConfig.json");
        if (!Files.isRegularFile(path)) return Collections.unmodifiableMap(map);
        try {
            JsonElement root = JsonParser.parseString(Files.readString(path));
            if (root.isJsonArray()) {
                for (JsonElement el : root.getAsJsonArray()) {
                    if (!el.isJsonObject()) continue;
                    parseRow(el.getAsJsonObject(), map);
                }
            } else if (root.isJsonObject()) {
                for (var e : root.getAsJsonObject().entrySet()) {
                    if (e.getValue().isJsonObject()) parseRow(e.getValue().getAsJsonObject(), map);
                }
            }
        } catch (IOException ignored) {
        }
        return Collections.unmodifiableMap(map);
    }

    private static void parseRow(JsonObject obj, Map<Integer, CollegeEntry> map) {
        int id = optInt(obj, "ID");
        if (id <= 0) return;
        int stageId = optInt(obj, "StageID");
        int rewardId = optInt(obj, "RewardID");
        int tutorialId = optInt(obj, "TutorialID");
        List<Integer> trials = readIntList(obj, "TrialAvatarList");
        List<Integer> aims = readIntList(obj, "AimList");
        map.put(id, new CollegeEntry(id, stageId, rewardId, tutorialId, List.copyOf(trials), List.copyOf(aims)));
    }

    private static int optInt(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsInt() : 0;
    }

    private static List<Integer> readIntList(JsonObject o, String key) {
        List<Integer> out = new ArrayList<>();
        if (o.has(key) && o.get(key).isJsonArray()) {
            JsonArray arr = o.getAsJsonArray(key);
            for (JsonElement el : arr) {
                if (el.isJsonPrimitive()) out.add(el.getAsInt());
            }
        }
        return out;
    }
}
