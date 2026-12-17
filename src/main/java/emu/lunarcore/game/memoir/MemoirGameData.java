package emu.lunarcore.game.memoir;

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
 * Loads primary 4.7.54 ExcelOutput tables for the 4 permanent Conventional Memoir (常時略伝) events:
 * DrinkMaker (50009), Heliobus (50006), Museum (50002), and AetherDivide (50005).
 */
public final class MemoirGameData {

    // ---- DrinkMaker ----
    public record DrinkLevelEntry(int level, int levelUpExp) {}
    public record DrinkChallengeEntry(int challengeId, int rewardId, int unlockLevel, List<Integer> ingredients) {}
    public record DrinkFormulaEntry(int formulaId, List<Integer> ingredients) {}
    public record DrinkDayEntry(int dayId, List<Integer> guestSequences) {}

    // ---- Heliobus ----
    public record HeliobusPhaseEntry(int phaseId, int requiredFans) {}
    public record HeliobusRewardEntry(int level, int incomeTarget, int rewardQuestId) {}
    public record HeliobusPostEntry(int postId, List<Integer> playerComments) {}
    public record HeliobusChallengeEntry(int challengeId, int eventId, int rewardId, int unlockPhase, int mazeBuff) {}

    // ---- Museum ----
    public record MuseumPhaseEntry(int phaseId, int requiredFund, int unlockAreaId, int renewPointCost) {}
    public record MuseumAreaLevelEntry(int areaId, int level, int fundCost, int renewPoint, int reqA, int reqB, int reqC) {}
    public record MuseumStuffEntry(int itemId, int recruitPrice, int statsA, int statsB, int statsC, int collectedReward, boolean initial, int unlockPhase) {}
    public record MuseumItemEntry(int itemId, int areaId, int collectedReward, boolean initial, int unlockPhase, int renewPoint) {}
    public record MuseumRandomEventEntry(int eventId, List<Integer> options) {}

    // ---- AetherDivide ----
    public record AetherSpiritEntry(int spiritId, int maxPromotion, int slotCount) {}
    public record AetherPassiveEntry(int itemId, int rarity) {}
    public record AetherChallengeEntry(int challengeId, int eventId, int rewardId, int rank, int battleAreaId) {}

    public record Snapshot(
            Map<Integer, DrinkLevelEntry> drinkLevels,
            Map<Integer, DrinkChallengeEntry> drinkChallenges,
            Map<Integer, DrinkFormulaEntry> drinkFormulas,
            Map<Integer, DrinkDayEntry> drinkDays,
            List<Integer> drinkCheersGroups,
            Map<Integer, HeliobusPhaseEntry> heliobusPhases,
            Map<Integer, HeliobusRewardEntry> heliobusRewards,
            Map<Integer, HeliobusPostEntry> heliobusPosts,
            List<Integer> heliobusSkills,
            Map<Integer, HeliobusChallengeEntry> heliobusChallenges,
            Map<Integer, MuseumPhaseEntry> museumPhases,
            List<Integer> museumAreaIds,
            Map<Integer, Map<Integer, MuseumAreaLevelEntry>> museumAreaLevels,
            Map<Integer, MuseumStuffEntry> museumStaff,
            Map<Integer, MuseumItemEntry> museumExhibits,
            Map<Integer, MuseumRandomEventEntry> museumRandomEvents,
            Map<Integer, AetherSpiritEntry> aetherSpirits,
            Map<Integer, AetherPassiveEntry> aetherPassives,
            Map<Integer, AetherChallengeEntry> aetherChallenges
    ) {}

    private static volatile Snapshot cache;

    private MemoirGameData() {}

    public static Snapshot get() {
        Snapshot s = cache;
        if (s != null) return s;
        synchronized (MemoirGameData.class) {
            if (cache == null) {
                cache = load();
            }
            return cache;
        }
    }

    public static void reload() {
        synchronized (MemoirGameData.class) {
            cache = load();
        }
    }

    private static Snapshot load() {
        Path ex = Path.of(LunarCore.getConfig().getResourceDir(), "ExcelOutput");

        // DrinkMaker
        Map<Integer, DrinkLevelEntry> drinkLevels = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("DrinkMakerLevel.json"))) {
            int lv = optInt(o, "Level");
            if (lv > 0) drinkLevels.put(lv, new DrinkLevelEntry(lv, Math.max(100, optInt(o, "LevelUpExp"))));
        }
        Map<Integer, DrinkChallengeEntry> drinkChallenges = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("DrinkMakerChallenge.json"))) {
            int id = optInt(o, "ChallengeID");
            if (id > 0) {
                drinkChallenges.put(id, new DrinkChallengeEntry(
                        id, optInt(o, "ChallengeRewardID"), optInt(o, "UnlockLevel"),
                        readIntList(o, "ChallengeIngredientList")));
            }
        }
        Map<Integer, DrinkFormulaEntry> drinkFormulas = new LinkedHashMap<>();
        int formulaFallback = 1;
        for (JsonObject o : readRows(ex.resolve("DrinkMakerFormula.json"))) {
            int id = optInt(o, "FormulaID");
            if (id <= 0) id = optInt(o, "ID");
            if (id <= 0) id = formulaFallback++;
            drinkFormulas.put(id, new DrinkFormulaEntry(id, readIntList(o, "IngredientList")));
        }
        Map<Integer, DrinkDayEntry> drinkDays = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("DrinkMakerDay.json"))) {
            int day = optInt(o, "DayID");
            if (day > 0) drinkDays.put(day, new DrinkDayEntry(day, readIntList(o, "GuestSequenceList")));
        }
        List<Integer> cheersGroups = new ArrayList<>();
        for (JsonObject o : readRows(ex.resolve("DrinkMakerCheersGuest.json"))) {
            int gid = optInt(o, "GroupID");
            if (gid > 0 && !cheersGroups.contains(gid)) cheersGroups.add(gid);
        }

        // Heliobus
        Map<Integer, HeliobusPhaseEntry> heliobusPhases = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("HeliobusPhase.json"))) {
            int id = optInt(o, "HeliobusPhaseID");
            if (id > 0) heliobusPhases.put(id, new HeliobusPhaseEntry(id, optInt(o, "PhaseFans")));
        }
        Map<Integer, HeliobusRewardEntry> heliobusRewards = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("HeliobusReward.json"))) {
            int lv = optInt(o, "Level");
            if (lv >= 0) heliobusRewards.put(lv, new HeliobusRewardEntry(lv, optInt(o, "IncomeTarget"), optInt(o, "RewardQuestID")));
        }
        Map<Integer, HeliobusPostEntry> heliobusPosts = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("HeliobusPost.json"))) {
            int id = optInt(o, "HeliobusPostID");
            if (id <= 0) id = optInt(o, "PostID");
            if (id <= 0) id = optInt(o, "ID");
            if (id > 0) heliobusPosts.put(id, new HeliobusPostEntry(id, readIntList(o, "PlayerCommentIDList")));
        }
        List<Integer> heliobusSkills = new ArrayList<>();
        for (JsonObject o : readRows(ex.resolve("HeliobusSkill.json"))) {
            int sid = optInt(o, "HeliobusSkillID");
            if (sid > 0 && !heliobusSkills.contains(sid)) heliobusSkills.add(sid);
        }
        Map<Integer, HeliobusChallengeEntry> heliobusChallenges = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("HeliobusChallengeStage.json"))) {
            int id = optInt(o, "ChallengeID");
            if (id > 0) {
                heliobusChallenges.put(id, new HeliobusChallengeEntry(
                        id, optInt(o, "EventID"), optInt(o, "RewardID"),
                        optInt(o, "UnlockPhase"), optInt(o, "HeliobusMazeBuff")));
            }
        }

        // Museum
        Map<Integer, MuseumPhaseEntry> museumPhases = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("MuseumPhase.json"))) {
            int id = optInt(o, "MuseumPhaseID");
            if (id > 0) {
                museumPhases.put(id, new MuseumPhaseEntry(
                        id, optInt(o, "PhaseFund"), optInt(o, "UnlockAreaID"), optInt(o, "RenewPointCost")));
            }
        }
        List<Integer> museumAreaIds = new ArrayList<>();
        for (JsonObject o : readRows(ex.resolve("MuseumAreaConfig.json"))) {
            int id = optInt(o, "AreaID");
            if (id > 0 && !museumAreaIds.contains(id)) museumAreaIds.add(id);
        }
        Map<Integer, Map<Integer, MuseumAreaLevelEntry>> museumAreaLevels = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("MuseumArea.json"))) {
            int areaId = optInt(o, "AreaID");
            int lv = optInt(o, "Level");
            if (areaId > 0 && lv > 0) {
                museumAreaLevels.computeIfAbsent(areaId, k -> new LinkedHashMap<>())
                        .put(lv, new MuseumAreaLevelEntry(
                                areaId, lv, optInt(o, "FundCost"), optInt(o, "RenewPoint"),
                                optInt(o, "RequireStatsA"), optInt(o, "RequireStatsB"), optInt(o, "RequireStatsC")));
            }
        }
        Map<Integer, MuseumStuffEntry> museumStaff = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("MuseumStuff.json"))) {
            int id = optInt(o, "ItemID");
            if (id > 0) {
                museumStaff.put(id, new MuseumStuffEntry(
                        id, optInt(o, "RecruitPrice"), optInt(o, "StatsA"), optInt(o, "StatsB"), optInt(o, "StatsC"),
                        optInt(o, "CollectedReward"), optBool(o, "IsInitial"), optInt(o, "UnlockPhase")));
            }
        }
        Map<Integer, MuseumItemEntry> museumExhibits = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("MuseumItem.json"))) {
            int id = optInt(o, "ItemID");
            if (id > 0) {
                museumExhibits.put(id, new MuseumItemEntry(
                        id, optInt(o, "AreaID"), optInt(o, "CollectedReward"),
                        optBool(o, "IsInitial"), optInt(o, "UnlockPhase"), optInt(o, "RenewPoint")));
            }
        }
        Map<Integer, MuseumRandomEventEntry> museumRandomEvents = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("MuseumRandomEventConfig.json"))) {
            int id = optInt(o, "RandomEventID");
            if (id > 0) museumRandomEvents.put(id, new MuseumRandomEventEntry(id, readIntList(o, "EventTypeParameter")));
        }

        // AetherDivide
        Map<Integer, AetherSpiritEntry> aetherSpirits = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("AetherDivideSpirit.json"))) {
            int id = optInt(o, "AvatarID");
            if (id > 0) {
                int maxPromo = Math.max(1, optInt(o, "MaxPromotion"));
                int slots = o.has("PassiveSkillSlotList") && o.get("PassiveSkillSlotList").isJsonArray()
                        ? o.getAsJsonArray("PassiveSkillSlotList").size() : 2;
                aetherSpirits.put(id, new AetherSpiritEntry(id, maxPromo, Math.max(1, slots)));
            }
        }
        Map<Integer, AetherPassiveEntry> aetherPassives = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("AetherDividePassiveSkill.json"))) {
            int id = optInt(o, "ItemID");
            if (id > 0) aetherPassives.put(id, new AetherPassiveEntry(id, optInt(o, "Rarity")));
        }
        Map<Integer, AetherChallengeEntry> aetherChallenges = new LinkedHashMap<>();
        for (JsonObject o : readRows(ex.resolve("AetherDivideChallengeList.json"))) {
            int id = optInt(o, "ID");
            if (id > 0) {
                aetherChallenges.put(id, new AetherChallengeEntry(
                        id, optInt(o, "EventID"), optInt(o, "RewardID"),
                        optInt(o, "Rank"), optInt(o, "BattleAreaID")));
            }
        }

        return new Snapshot(
                Collections.unmodifiableMap(drinkLevels),
                Collections.unmodifiableMap(drinkChallenges),
                Collections.unmodifiableMap(drinkFormulas),
                Collections.unmodifiableMap(drinkDays),
                Collections.unmodifiableList(cheersGroups),
                Collections.unmodifiableMap(heliobusPhases),
                Collections.unmodifiableMap(heliobusRewards),
                Collections.unmodifiableMap(heliobusPosts),
                Collections.unmodifiableList(heliobusSkills),
                Collections.unmodifiableMap(heliobusChallenges),
                Collections.unmodifiableMap(museumPhases),
                Collections.unmodifiableList(museumAreaIds),
                Collections.unmodifiableMap(museumAreaLevels),
                Collections.unmodifiableMap(museumStaff),
                Collections.unmodifiableMap(museumExhibits),
                Collections.unmodifiableMap(museumRandomEvents),
                Collections.unmodifiableMap(aetherSpirits),
                Collections.unmodifiableMap(aetherPassives),
                Collections.unmodifiableMap(aetherChallenges));
    }

    private static List<JsonObject> readRows(Path path) {
        if (!Files.isRegularFile(path)) return List.of();
        try {
            JsonElement root = JsonParser.parseString(Files.readString(path));
            List<JsonObject> rows = new ArrayList<>();
            if (root.isJsonArray()) {
                for (JsonElement el : root.getAsJsonArray()) {
                    if (el.isJsonObject()) rows.add(el.getAsJsonObject());
                }
            } else if (root.isJsonObject()) {
                for (var entry : root.getAsJsonObject().entrySet()) {
                    if (entry.getValue().isJsonObject()) rows.add(entry.getValue().getAsJsonObject());
                }
            }
            return rows;
        } catch (IOException | RuntimeException e) {
            LunarCore.getLogger().warn("Failed to load Memoir Excel {}: {}", path.getFileName(), e.getMessage());
            return List.of();
        }
    }

    private static int optInt(JsonObject o, String key) {
        JsonElement el = o.get(key);
        return (el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) ? el.getAsInt() : 0;
    }

    private static boolean optBool(JsonObject o, String key) {
        JsonElement el = o.get(key);
        return el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isBoolean() && el.getAsBoolean();
    }

    private static List<Integer> readIntList(JsonObject o, String key) {
        JsonElement el = o.get(key);
        if (el == null || !el.isJsonArray()) return List.of();
        List<Integer> out = new ArrayList<>();
        for (JsonElement item : el.getAsJsonArray()) {
            if (item.isJsonPrimitive() && item.getAsJsonPrimitive().isNumber()) out.add(item.getAsInt());
        }
        return Collections.unmodifiableList(out);
    }
}
