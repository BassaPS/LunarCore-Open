package emu.lunarcore.game.activity;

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

/** Loads primary 4.7.52 ExcelOutput tables for Login, 2x MultipleDrop, FeverTime, StrongChallenge, and RogueEndless events. */
public final class ActivityEventGameData {
    public record LoginEntry(int id, int moduleId, List<Integer> rewardIds) {}
    public record MultipleDropEntry(int id, List<String> farmTypes, int countValue, int dropMultiple, boolean dailyReset) {}
    public record FeverTimeEntry(int id, int stageId, List<Integer> specialAvatars, List<Integer> buffIds) {}
    public record RogueEndlessRewardEntry(int level, int requiredPoints, int rewardId) {}

    public record Snapshot(
            Map<Integer, LoginEntry> loginEvents,
            Map<Integer, MultipleDropEntry> multipleDrops,
            Map<Integer, FeverTimeEntry> feverTimeStages,
            Map<Integer, RogueEndlessRewardEntry> rogueEndlessRewards
    ) {}

    private static volatile Snapshot cache;

    private ActivityEventGameData() {}

    public static Snapshot get() {
        var s = cache;
        if (s != null) return s;
        synchronized (ActivityEventGameData.class) {
            if (cache == null) cache = load();
            return cache;
        }
    }

    private static Snapshot load() {
        Path ex = Path.of(LunarCore.getConfig().getResourceDir(), "ExcelOutput");
        Map<Integer, LoginEntry> logins = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("ActivityLoginConfig.json"))) {
            int id = optInt(o, "ID");
            if (id <= 0) continue;
            logins.put(id, new LoginEntry(id, optInt(o, "ActivityModuleID"), readIntList(o, "RewardList")));
        }

        Map<Integer, MultipleDropEntry> drops = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("ActivityFarmMultipleDrop.json"))) {
            int id = optInt(o, "ID");
            if (id <= 0) continue;
            List<String> types = readStrList(o, "MultipleDropTypeList");
            int cnt = Math.max(1, optInt(o, "CountValue"));
            int mult = Math.max(2, optInt(o, "DropMultiple"));
            // Spec §A-6: 花が育む繁生 (COCOON/COCOON3: 12/day) & 世を満たす異器 (RELIC: 3/day) reset daily; 次元界分裂 (ROGUE: 12) is period-cumulative
            boolean daily = types.stream().noneMatch(t -> t.toUpperCase().contains("ROGUE"));
            drops.put(id, new MultipleDropEntry(id, List.copyOf(types), cnt, mult, daily));
        }

        Map<Integer, FeverTimeEntry> fevers = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("ActivityFeverTimeConfig.json"))) {
            int id = optInt(o, "FeverTimeID");
            if (id <= 0) id = optInt(o, "ID");
            if (id <= 0) continue;
            int stageId = optInt(o, "EventID");
            if (stageId <= 0) stageId = optInt(o, "StageID");
            List<Integer> buffs = new ArrayList<>();
            buffs.addAll(readIntList(o, "P3MazeBuffID"));
            buffs.addAll(readIntList(o, "P1AvailableBuffList"));
            buffs.addAll(readIntList(o, "P2AvailableBuffList"));
            fevers.put(id, new FeverTimeEntry(id, stageId, readIntList(o, "SpecialAvatarList"), List.copyOf(buffs)));
        }

        Map<Integer, RogueEndlessRewardEntry> endless = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("ActivityRewardRogueEndless.json"))) {
            int lv = optInt(o, "RewardLevel");
            if (lv <= 0) continue;
            endless.put(lv, new RogueEndlessRewardEntry(lv, optInt(o, "RewardPoint"), optInt(o, "RewardID")));
        }

        return new Snapshot(
                Collections.unmodifiableMap(logins),
                Collections.unmodifiableMap(drops),
                Collections.unmodifiableMap(fevers),
                Collections.unmodifiableMap(endless)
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

    private static List<Integer> readIntList(JsonObject o, String key) {
        List<Integer> out = new ArrayList<>();
        if (o.has(key) && o.get(key).isJsonArray()) {
            for (JsonElement el : o.getAsJsonArray(key)) {
                if (el.isJsonPrimitive()) out.add(el.getAsInt());
            }
        }
        return out;
    }

    private static List<String> readStrList(JsonObject o, String key) {
        List<String> out = new ArrayList<>();
        if (o.has(key) && o.get(key).isJsonArray()) {
            for (JsonElement el : o.getAsJsonArray(key)) {
                if (el.isJsonPrimitive()) out.add(el.getAsString());
            }
        }
        return out;
    }
}
