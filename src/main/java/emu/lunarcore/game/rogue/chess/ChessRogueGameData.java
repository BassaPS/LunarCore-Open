package emu.lunarcore.game.rogue.chess;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import emu.lunarcore.LunarCore;

/**
 * Loads primary 4.7.52 ExcelOutput tables for:
 * - Simulated Universe: Swarm Disaster (宇宙の蝗害 / RogueDLC*)
 * - Simulated Universe: Gold and Gears (黄金と機械 / RogueNous*)
 */
public final class ChessRogueGameData {
    public record AreaEntry(int areaId, boolean isNous, String groupId, String difficulty,
                            int recommendLevel, List<Integer> layerIds, List<Integer> difficultyIds) {}
    public record AeonEntry(int aeonId, int rogueBuffType, int mazeBuffId) {}
    public record DiceBranchEntry(int branchId, List<Integer> defaultSurfaces) {}
    public record TalentEntry(int talentId, int costItemId, int costNum, List<Integer> nextTalentIds) {}
    public record ConundrumEntry(int difficultyId, String type, int sort) {}

    private static volatile Snapshot cache;

    public record Snapshot(
            Map<Integer, AreaEntry> areas,
            Map<Integer, AeonEntry> swarmAeons,
            Map<Integer, AeonEntry> nousAeons,
            List<Integer> swarmDiceSurfaces,
            Map<Integer, DiceBranchEntry> nousDiceBranches,
            List<Integer> nousDiceSurfaces,
            Map<Integer, TalentEntry> swarmTalents,
            Map<Integer, TalentEntry> nousTalents,
            Map<Integer, ConundrumEntry> nousConundrums,
            List<Integer> nousMainStoryIds,
            List<Integer> nousSubStoryIds,
            List<Integer> swarmStoryIds
    ) {}

    private ChessRogueGameData() {}

    public static Snapshot get() {
        var s = cache;
        if (s != null) return s;
        synchronized (ChessRogueGameData.class) {
            if (cache == null) cache = load();
            return cache;
        }
    }

    private static Snapshot load() {
        Path ex = Path.of(LunarCore.getConfig().getResourceDir(), "ExcelOutput");
        Map<Integer, AreaEntry> areas = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("RogueDLCArea.json"))) {
            int areaId = optInt(o, "AreaID");
            if (areaId <= 0) continue;
            String subType = optStr(o, "SubType");
            boolean isNous = "ChessRogueNous".equalsIgnoreCase(subType) || areaId >= 300;
            areas.put(areaId, new AreaEntry(
                    areaId,
                    isNous,
                    optStr(o, "AreaGroupID"),
                    optStr(o, "Difficulty"),
                    optInt(o, "RecommendLevel"),
                    readIntList(o, "LayerIDList"),
                    readIntList(o, "DifficultyID")
            ));
        }

        Map<Integer, AeonEntry> swarmAeons = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("RogueDLCAeon.json"))) {
            int id = optInt(o, "AeonID");
            if (id <= 0) id = optInt(o, "RogueBuffType");
            if (id <= 0) continue;
            List<Integer> p1 = readIntList(o, "EffectParam1");
            swarmAeons.put(id, new AeonEntry(id, optInt(o, "RogueBuffType"), p1.isEmpty() ? 0 : p1.get(0)));
        }

        Map<Integer, AeonEntry> nousAeons = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("RogueNousAeon.json"))) {
            int id = optInt(o, "AeonID");
            if (id <= 0) continue;
            List<Integer> p1 = readIntList(o, "EffectParam1");
            nousAeons.put(id, new AeonEntry(id, optInt(o, "RogueBuffType"), p1.isEmpty() ? 0 : p1.get(0)));
        }

        List<Integer> swarmDiceSurfaces = new ArrayList<>();
        for (JsonObject o : readRows(ex.resolve("RogueDLCAeonDiceSurface.json"))) {
            int id = optInt(o, "SurfaceID");
            if (id <= 0) id = optInt(o, "ID");
            if (id > 0) swarmDiceSurfaces.add(id);
        }

        Map<Integer, DiceBranchEntry> nousDiceBranches = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("RogueNousDiceBranch.json"))) {
            int branchId = optInt(o, "BranchID");
            if (branchId <= 0) branchId = optInt(o, "ID");
            if (branchId <= 0) continue;
            List<Integer> faces = readIntList(o, "RecommendSurfaceList");
            if (faces.size() > 6) faces = new ArrayList<>(faces.subList(0, 6));
            nousDiceBranches.put(branchId, new DiceBranchEntry(branchId, List.copyOf(faces)));
        }

        List<Integer> nousDiceSurfaces = new ArrayList<>();
        for (JsonObject o : readRows(ex.resolve("RogueNousDiceSurface.json"))) {
            int id = optInt(o, "SurfaceID");
            if (id <= 0) id = optInt(o, "ID");
            if (id > 0) nousDiceSurfaces.add(id);
        }

        Map<Integer, TalentEntry> swarmTalents = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("RogueDLCAeonTalent.json"))) {
            int id = optInt(o, "AeonTalentID");
            if (id <= 0) continue;
            swarmTalents.put(id, new TalentEntry(id, 0, optInt(o, "UnlockAeonDimensionPoint"), List.of()));
        }

        Map<Integer, TalentEntry> nousTalents = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("RogueNousTalent.json"))) {
            int id = optInt(o, "TalentID");
            if (id <= 0) id = optInt(o, "ID");
            if (id <= 0) continue;
            int costItem = 281013;
            int costNum = 100;
            if (o.has("Cost") && o.get("Cost").isJsonArray() && !o.getAsJsonArray("Cost").isEmpty()) {
                var c0 = o.getAsJsonArray("Cost").get(0).getAsJsonObject();
                costItem = optInt(c0, "ItemID");
                costNum = optInt(c0, "ItemNum");
            }
            nousTalents.put(id, new TalentEntry(id, costItem, costNum, readIntList(o, "NextTalentIDList")));
        }

        Map<Integer, ConundrumEntry> nousConundrums = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("RogueNousDifficultyLevel.json"))) {
            int id = optInt(o, "DifficultyID");
            if (id <= 0) continue;
            nousConundrums.put(id, new ConundrumEntry(id, optStr(o, "DifficultyType"), optInt(o, "Sort")));
        }

        List<Integer> nousMainStoryIds = new ArrayList<>();
        for (JsonObject o : readRows(ex.resolve("RogueNousMainStory.json"))) {
            int id = optInt(o, "StoryID");
            if (id <= 0) id = optInt(o, "MainStoryID");
            if (id <= 0) id = optInt(o, "ID");
            if (id > 0) nousMainStoryIds.add(id);
        }

        List<Integer> nousSubStoryIds = new ArrayList<>();
        for (JsonObject o : readRows(ex.resolve("RogueNousSubStory.json"))) {
            int id = optInt(o, "SubStoryID");
            if (id <= 0) id = optInt(o, "ID");
            if (id > 0) nousSubStoryIds.add(id);
        }

        List<Integer> swarmStoryIds = new ArrayList<>();
        for (JsonObject o : readRows(ex.resolve("RogueDLCMainStory.json"))) {
            int id = optInt(o, "StoryID");
            if (id <= 0) id = optInt(o, "ID");
            if (id > 0) swarmStoryIds.add(id);
        }

        return new Snapshot(
                Collections.unmodifiableMap(areas),
                Collections.unmodifiableMap(swarmAeons),
                Collections.unmodifiableMap(nousAeons),
                List.copyOf(swarmDiceSurfaces),
                Collections.unmodifiableMap(nousDiceBranches),
                List.copyOf(nousDiceSurfaces),
                Collections.unmodifiableMap(swarmTalents),
                Collections.unmodifiableMap(nousTalents),
                Collections.unmodifiableMap(nousConundrums),
                List.copyOf(nousMainStoryIds),
                List.copyOf(nousSubStoryIds),
                List.copyOf(swarmStoryIds)
        );
    }

    private static List<JsonObject> readRows(Path path) {
        List<JsonObject> list = new ArrayList<>();
        if (!Files.isRegularFile(path)) return list;
        try {
            JsonElement root = JsonParser.parseString(Files.readString(path));
            if (root.isJsonArray()) {
                for (JsonElement el : root.getAsJsonArray()) {
                    if (el.isJsonObject()) list.add(el.getAsJsonObject());
                }
            } else if (root.isJsonObject()) {
                for (var e : root.getAsJsonObject().entrySet()) {
                    if (e.getValue().isJsonObject()) list.add(e.getValue().getAsJsonObject());
                }
            }
        } catch (IOException ignored) {
        }
        return list;
    }

    private static int optInt(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsInt() : 0;
    }

    private static String optStr(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
    }

    private static List<Integer> readIntList(JsonObject o, String key) {
        List<Integer> out = new ArrayList<>();
        if (o.has(key) && o.get(key).isJsonArray()) {
            for (JsonElement el : o.getAsJsonArray(key)) {
                if (el.isJsonPrimitive()) out.add(el.getAsInt());
            }
        }
        return out;
    }
}
