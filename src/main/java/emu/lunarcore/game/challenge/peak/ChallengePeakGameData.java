package emu.lunarcore.game.challenge.peak;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import emu.lunarcore.LunarCore;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.config.FloorInfo;
import emu.lunarcore.data.config.GroupInfo;
import emu.lunarcore.data.config.MonsterInfo;
import emu.lunarcore.data.resource.ExcelMap;
import emu.lunarcore.data.resource.GameResource;
import emu.lunarcore.data.resource.ResourceType;

/** Registered with the normal resource loader and configured native resource directory. */
public final class ChallengePeakGameData {
    private static final ExcelMap<Level> levelMap = new ExcelMap<>();
    private static final ExcelMap<Group> groupMap = new ExcelMap<>();
    private static final ExcelMap<Boss> bossMap = new ExcelMap<>();
    private static final ExcelMap<Reward> rewardMap = new ExcelMap<>();
    private static final ExcelMap<Target> targetMap = new ExcelMap<>();
    private static final ExcelMap<MonsterLink> monsterLinkMap = new ExcelMap<>();
    private static final ExcelMap<Template> templateMap = new ExcelMap<>();
    private static Map<Integer, Arena> arenas;

    private ChallengePeakGameData() {}
    public static Level level(int id) { return levelMap.get(id); }
    public static Boss boss(int id) { return bossMap.get(id); }
    public static Group group(int id) { return groupMap.get(id); }
    public static Target target(int id) { return targetMap.get(id); }
    public static List<Group> groups() { return groupMap.values().stream().sorted(Comparator.comparingInt(row -> row.ID)).toList(); }
    public static List<Reward> rewards(int id) { return rewardMap.values().stream().filter(row -> row.RewardGroupID == id).sorted(Comparator.comparingInt(row -> row.ID)).toList(); }
    public static Group groupFor(int level) { return groups().stream().filter(row -> row.BossLevelID == level || java.util.Arrays.stream(row.PreLevelIDList).anyMatch(id -> id == level)).findFirst().orElse(null); }
    public static boolean isBoss(int id) { return bossMap.containsKey(id); }

    public record Arena(int entranceId, int mazeGroupId, int npcMonsterId) {}

    public static synchronized Arena arena(int levelId) {
        if (arenas == null) loadArenas();
        return arenas.get(levelId);
    }

    private static void loadArenas() {
        Map<Integer, Arena> result = new HashMap<>();
        try {
            Path custom = Path.of(LunarCore.getConfig().getDataDir(), "ChallengePeak.json");
            JsonObject config;
            if (Files.isRegularFile(custom)) {
                try (var reader = Files.newBufferedReader(custom, StandardCharsets.UTF_8)) { config = JsonParser.parseReader(reader).getAsJsonObject(); }
            } else {
                var stream = ChallengePeakGameData.class.getResourceAsStream("/peak4752/arenas.json");
                if (stream == null) throw new IllegalStateException("Missing pinned Peak arena resource");
                try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) { config = JsonParser.parseReader(reader).getAsJsonObject(); }
            }
            var entries = config.has("ChallengePeak") ? config.getAsJsonArray("ChallengePeak") : config.getAsJsonArray("challenge_peak");
            if (entries == null) throw new IllegalStateException("ChallengePeak arena configuration has no groups");
            for (var entry : entries) {
                var row = entry.getAsJsonObject();
                int defaultNpc = row.has("npc_monster_id_default") ? row.get("npc_monster_id_default").getAsInt() : 0;
                for (var stage : row.getAsJsonObject("stages").entrySet()) {
                    var value = stage.getValue().getAsJsonObject();
                    result.put(Integer.parseInt(stage.getKey()), new Arena(value.get("map_entrance_id").getAsInt(),
                            value.get("maze_group_id").getAsInt(), value.has("npc_monster_id") ? value.get("npc_monster_id").getAsInt() : defaultNpc));
                }
            }
            deriveMissingArenas(result);
            arenas = Map.copyOf(result);
        } catch (Exception e) {
            throw new IllegalStateException("Could not load configured Peak arenas", e);
        }
    }

    /** Pinned M7H rule: newest unused 301xx arena floor and its first co-located placeholders. */
    private static void deriveMissingArenas(Map<Integer, Arena> result) {
        HashSet<Integer> used = new HashSet<>();
        for (var challenge : GameData.getChallengeExcelMap()) addFloor(used, challenge.getMapEntranceID());
        for (Arena arena : result.values()) addFloor(used, arena.entranceId());
        // Reserve ChallengeHoriz arena floor (30150001) so Peak never steals it.
        used.add(30150001);
        List<Group> missing = groups().stream().filter(group -> !result.containsKey(group.BossLevelID))
                .sorted(Comparator.comparingInt((Group group) -> group.ID).reversed()).toList();
        if (missing.isEmpty()) return;
        Map<Integer, Integer> unused301PlanesByFloor = new LinkedHashMap<>();
        for (var row : GameData.getMapEntranceExcelMap().values()) {
            int fId = row.getFloorID();
            if (fId / 100000 == 301 && !used.contains(fId)) {
                unused301PlanesByFloor.putIfAbsent(fId, row.getPlaneID());
            }
        }
        List<Map.Entry<Integer, Integer>> candidates = unused301PlanesByFloor.entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<Integer, Integer> e) -> e.getKey()).reversed()).toList();
        int next = 0;
        for (var cand : candidates) {
            if (next >= missing.size()) break;
            FloorInfo floor = GameData.getFloorInfo(cand.getValue(), cand.getKey());
            if (floor == null) continue;
            List<GroupInfo> placeholders = floor.getGroups().values().stream().filter(group -> placeholder(group) != null)
                    .sorted(Comparator.comparingInt(GroupInfo::getId)).toList();
            if (placeholders.isEmpty()) continue;
            MonsterInfo first = placeholder(placeholders.get(0));
            List<GroupInfo> sameSpot = placeholders.stream().filter(group -> {
                MonsterInfo m = placeholder(group);
                return Math.abs(m.PosX - first.PosX) <= 0.5f && Math.abs(m.PosY - first.PosY) <= 0.5f && Math.abs(m.PosZ - first.PosZ) <= 0.5f;
            }).toList();
            int entrance = GameData.getMapEntranceExcelMap().values().stream().filter(row -> row.getFloorID() == floor.getFloorID()).mapToInt(row -> row.getId()).min().orElse(0);
            if (entrance == 0) continue;
            Group group = missing.get(next++);
            for (int level : group.PreLevelIDList) result.put(level, new Arena(entrance, sameSpot.get(0).getId(), 0));
            result.put(group.BossLevelID, new Arena(entrance, sameSpot.get(Math.min(1, sameSpot.size() - 1)).getId(), 0));
        }
    }

    private static MonsterInfo placeholder(GroupInfo group) { return group.getMonsterList().stream().filter(monster -> monster.ID == 200001 && monster.getEventID() == 99999011 && !monster.IsDelete).findFirst().orElse(null); }
    private static void addFloor(HashSet<Integer> used, int entrance) { var row = GameData.getMapEntranceExcelMap().get(entrance); if (row != null) used.add(row.getFloorID()); }

    public static int npcFor(int stageId, Arena arena) {
        if (arena.npcMonsterId() > 0) return arena.npcMonsterId();
        var stage = GameData.getStageExcelMap().get(stageId);
        if (stage == null || stage.getMonsterWaves().isEmpty()) return 0;
        var lastWave = stage.getMonsterWaves().get(stage.getMonsterWaves().size() - 1);
        if (lastWave.isEmpty()) return 0;
        MonsterLink monster = monsterLinkMap.get(lastWave.getInt(0));
        Template template = monster == null ? null : templateMap.get(monster.MonsterTemplateID);
        if (template == null || template.NPCMonsterList.length == 0) return 0;
        return template.NPCMonsterList[Math.min(1, template.NPCMonsterList.length - 1)];
    }

    public static boolean playable(int levelId, boolean hard) {
        Level level = level(levelId); Arena arena = arena(levelId);
        if (level == null || arena == null) return false;
        var entry = GameData.getMapEntranceExcelMap().get(arena.entranceId());
        var floor = entry == null ? null : GameData.getFloorInfo(entry.getPlaneID(), entry.getFloorID());
        if (floor == null || !floor.getGroups().containsKey(arena.mazeGroupId())) return false;
        var mazeGroup = floor.getGroups().get(arena.mazeGroupId());
        int[] stages = hard && boss(levelId) != null ? boss(levelId).HardEventIDList : level.EventIDList;
        if (stages.length == 0) return false;
        for (int index = 0; index < stages.length; index++) {
            int id = stages[index]; int configId = 200001 + index;
            var stage = GameData.getStageExcelMap().get(id);
            if (stage == null || stage.getMonsterWaves().isEmpty() || !GameData.getNpcMonsterExcelMap().containsKey(npcFor(id, arena))
                    || mazeGroup.getMonsterList().stream().noneMatch(monster -> monster.ID == configId && !monster.IsDelete)) return false;
        }
        return true;
    }

    @ResourceType(name = {"ChallengePeakConfig.json"}, gameDataClass = ChallengePeakGameData.class)
    public static final class Level extends GameResource {
        public int ID; public int[] EventIDList = {}; public int[] NormalTargetList = {}; public int[] TagList = {};
        @Override public int getId() { return ID; }
    }
    @ResourceType(name = {"ChallengePeakGroupConfig.json"}, gameDataClass = ChallengePeakGameData.class)
    public static final class Group extends GameResource {
        public int ID; public int[] PreLevelIDList = {}; public int BossLevelID; public int RewardGroupID; public int ActivityModule;
        @Override public int getId() { return ID; }
    }
    @ResourceType(name = {"ChallengePeakBossConfig.json"}, gameDataClass = ChallengePeakGameData.class)
    public static final class Boss extends GameResource {
        public int ID; public int HardTarget; public int ColorMedalTarget; public int[] HardEventIDList = {}; public int[] HardTagList = {}; public int[] BuffList = {};
        @Override public int getId() { return ID; }
    }
    @ResourceType(name = {"ChallengePeakReward.json"}, gameDataClass = ChallengePeakGameData.class)
    public static final class Reward extends GameResource {
        public int ID; public int RewardGroupID; public String RewardType; public int TypeValue; public int RewardID;
        @Override public int getId() { return ID; }
    }
    @ResourceType(name = {"BattleTargetConfig.json"}, gameDataClass = ChallengePeakGameData.class)
    public static final class Target extends GameResource {
        public int ID; public int TargetParam; public String AbilityName; public String ParamType;
        @Override public int getId() { return ID; }
    }
    @ResourceType(name = {"MonsterConfig.json"}, gameDataClass = ChallengePeakGameData.class)
    public static final class MonsterLink extends GameResource {
        public int MonsterID; public int MonsterTemplateID;
        @Override public int getId() { return MonsterID; }
    }
    @ResourceType(name = {"MonsterTemplateConfig.json"}, gameDataClass = ChallengePeakGameData.class)
    public static final class Template extends GameResource {
        public int MonsterTemplateID; public int[] NPCMonsterList = {};
        @Override public int getId() { return MonsterTemplateID; }
    }
}
