package emu.lunarcore.game.rogue;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import com.google.gson.JsonParser;
import com.google.gson.annotations.SerializedName;
import emu.lunarcore.LunarCore;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.resource.ExcelMap;
import emu.lunarcore.data.resource.GameResource;
import emu.lunarcore.data.resource.ResourceType;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;

/** Native resource rows, isolated from ordinary-world tables and resource load order. */
public final class RogueGameData {
    private static final ExcelMap<Area> areaMap = new ExcelMap<>();
    private static final ExcelMap<Site> siteMap = new ExcelMap<>();
    private static final ExcelMap<Room> roomMap = new ExcelMap<>();
    private static final ExcelMap<Monster> monsterMap = new ExcelMap<>();
    private static final ExcelMap<MonsterGroup> monsterGroupMap = new ExcelMap<>();
    private static final ExcelMap<Aeon> aeonMap = new ExcelMap<>();
    private static final ExcelMap<Buff> buffMap = new ExcelMap<>();
    private static final ExcelMap<BuffGroup> buffGroupMap = new ExcelMap<>();
    private static final ExcelMap<Season> seasonMap = new ExcelMap<>();
    private static final ExcelMap<BattleEvent> battleEventMap = new ExcelMap<>();
    private static Map<Integer, int[]> roomPools;
    private static Map<Integer, Buff> buffTags;
    private static final Map<Integer, Boolean> availability = new HashMap<>();
    private RogueGameData() {}
    public static Area area(int id) { return areaMap.get(id); }
    public static Room room(int id) { return roomMap.get(id); }
    public static Monster monster(int id) { return monsterMap.get(id); }
    public static Aeon aeon(int id) { return aeonMap.get(id); }
    private static final class BanConfiguration {
        private static final int MAX_COUNT = load();
        private static int load() {
            try { return readMaxBannedAeons(Path.of(LunarCore.getConfig().getResourceDir(), "ExcelOutput", "ConstValueRogue.json")); }
            catch (java.io.IOException | RuntimeException unavailable) {
                LunarCore.getLogger().warn("Rogue banned-path rule unavailable in ConstValueRogue.json: {}", unavailable.getClass().getSimpleName());
                return -1;
            }
        }
    }
    public static int maxBannedAeons() { return BanConfiguration.MAX_COUNT; }
    public static int readMaxBannedAeons(Path file) throws java.io.IOException {
        try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            var values = JsonParser.parseReader(reader);
            if (!values.isJsonArray()) throw new IllegalArgumentException("invalid_rogue_constants_shape");
            Integer count = null;
            for (var value : values.getAsJsonArray()) {
                var row = value.getAsJsonObject();
                if (!row.has("ConstRogueName") || !"Rogue_Ban_Aeon_Max_Count".equals(row.get("ConstRogueName").getAsString())) continue;
                if (count != null) throw new IllegalArgumentException("duplicate_rogue_ban_limit");
                var encoded = row.get("ConstValue");
                if (encoded == null || !encoded.isJsonPrimitive() || !encoded.getAsJsonPrimitive().isString())
                    throw new IllegalArgumentException("invalid_rogue_ban_limit");
                count = Integer.parseInt(encoded.getAsString());
                if (count < 0) throw new IllegalArgumentException("invalid_rogue_ban_limit");
            }
            if (count == null) throw new IllegalArgumentException("missing_rogue_ban_limit");
            return count;
        }
    }
    public static Buff buff(int id, int level) { return buffMap.get(id * 100 + level); }
    public static Buff buffKey(int key) { return buffMap.get(key); }
    /** Resources are immutable after startup; do not regenerate graphs for every UI query. */
    public static synchronized boolean available(int areaId) {
        return availability.computeIfAbsent(areaId, id -> createRun(id, 1, List.of()) != null);
    }
    public static int battleEvent(int buffType) {
        String suffix = "Avatar_RogueBattleevent" + buffType + "_Config.json";
        return battleEventMap.stream().filter(row -> row.Config != null && row.Config.endsWith(suffix))
                .mapToInt(row -> row.BattleEventID).min().orElse(0);
    }
    public static List<Area> areas() { return areaMap.stream().sorted(Comparator.comparingInt(Area::getId)).toList(); }
    public static List<Aeon> aeons() { return aeonMap.stream().sorted(Comparator.comparingInt(Aeon::getId)).toList(); }
    public static List<Site> sites(int map) { return siteMap.stream().filter(row -> row.RogueMapID == map).sorted(Comparator.comparingInt(row -> row.SiteID)).toList(); }
    public static Site site(int map, int site) { return siteMap.get(map * 1000 + site); }
    public static List<Buff> pool(int id) {
        Map<Integer, Buff> result = new java.util.LinkedHashMap<>();
        expandPool(id, new java.util.HashSet<>(), result);
        return List.copyOf(result.values());
    }
    private static void expandPool(int id, java.util.Set<Integer> visited, Map<Integer, Buff> result) {
        Buff buff = tags().get(id);
        if (buff != null) { result.putIfAbsent(id, buff); return; }
        if (!visited.add(id)) return;
        BuffGroup group = buffGroupMap.get(id);
        if (group != null) for (int child : group.RogueBuffList) expandPool(child, visited, result);
    }
    private static synchronized Map<Integer, Buff> tags() {
        if (buffTags != null) return buffTags;
        Map<Integer, Buff> result = new HashMap<>();
        for (Buff buff : buffMap) if (buff.RogueBuffTag > 0 && result.putIfAbsent(buff.RogueBuffTag, buff) != null)
            throw new IllegalStateException("Duplicate native RogueBuffTag " + buff.RogueBuffTag);
        buffTags = Map.copyOf(result); return buffTags;
    }
    public static Season season(long now) {
        return seasonMap.stream().filter(row -> row.begin() <= now && now < row.end()).sorted(Comparator.comparingLong(Season::begin)).findFirst().orElse(null);
    }
    public static List<Buff> baseBuffs() { return buffMap.stream().filter(row -> row.MazeBuffLevel == 1 && "Normal".equals(row.BattleEventBuffType) && row.RogueBuffType >= 120 && row.RogueBuffType <= 126).sorted(Comparator.comparingInt(row -> row.MazeBuffID)).toList(); }
    public static int monsterId(int content) {
        // Pinned M7H: room content identifies the variant family, whose first row ends in 1.
        return monsterMap.containsKey(content * 10 + 1) ? content * 10 + 1 : 0;
    }
    public static List<Map.Entry<Integer, Double>> monsterCandidates(int content) {
        MonsterGroup group = monsterGroupMap.get(content);
        if (group == null) {
            int fallback = monsterId(content); var row = monster(fallback);
            return row == null || !GameData.getNpcMonsterExcelMap().containsKey(row.NpcMonsterID)
                    || !GameData.getStageExcelMap().containsKey(row.EventID) ? List.of() : List.of(Map.entry(fallback, 1.0));
        }
        List<Map.Entry<Integer, Double>> result = new ArrayList<>();
        for (var entry : group.RogueMonsterListAndWeight.entrySet()) {
            var monster = monster(entry.getKey());
            if (monster != null && Double.isFinite(entry.getValue()) && entry.getValue() > 0
                    && GameData.getNpcMonsterExcelMap().containsKey(monster.NpcMonsterID) && GameData.getStageExcelMap().containsKey(monster.EventID)) result.add(entry);
        }
        result.sort(Map.Entry.comparingByKey()); return result;
    }
    private static int chooseMonster(int content) {
        var rows = monsterCandidates(content); double total = rows.stream().mapToDouble(Map.Entry::getValue).sum();
        if (rows.isEmpty() || !Double.isFinite(total) || total <= 0) return 0;
        double roll = ThreadLocalRandom.current().nextDouble(total);
        for (var row : rows) { roll -= row.getValue(); if (roll < 0) return row.getKey(); }
        return rows.get(rows.size() - 1).getKey();
    }
    public static boolean usable(Room room) {
        if (room == null) return false;
        var entrance = GameData.getMapEntranceExcelMap().get(room.MapEntrance);
        if (entrance == null) return false;
        var floor = GameData.getFloorInfo(entrance.getPlaneID(), entrance.getFloorID());
        if (floor == null || floor.getAnchorInfo(room.GroupID, 1) == null || !floor.getGroups().containsKey(room.GroupID)) return false;
        int monsters = 0;
        for (int groupId : room.GroupWithContent.keySet()) {
            var group = floor.getGroups().get(groupId); if (group == null) return false;
            int count = (int)group.getMonsterList().stream().filter(info -> !info.isIsDelete() && !info.isIsClientOnly()).count();
            if (count > 0 && monsterCandidates(room.GroupWithContent.get(groupId)).isEmpty()) return false;
            monsters += count;
        }
        return room.RogueRoomType != 1 && room.RogueRoomType != 2 && room.RogueRoomType != 6 && room.RogueRoomType != 7 || monsters > 0;
    }
    public static RogueProgress.Run createRun(int areaId, int aeonId, List<Integer> roster) {
        Area area = area(areaId);
        if (area == null || aeon(aeonId) == null) return null;
        int map = area.AreaProgress * 100 + area.Difficulty;
        List<Site> sites = sites(map);
        if (sites.isEmpty()) return null;
        RogueProgress.Run run = new RogueProgress.Run();
        run.areaId = areaId; run.mapId = map; run.aeonId = aeonId; run.roster.addAll(roster);
        for (Site site : sites) {
            Room exact = room(map * 100 + site.SiteID);
            if (exact == null) exact = room(map * 100);
            // A present native direct room is authoritative. Never replace broken guide
            // content with a random normal room and call the guide playable.
            if (exact != null && !usable(exact)) return null;
            if (exact == null) {
                int[] configured = pools().get(site.SiteID);
                List<Room> candidates = configured == null ? List.of() : Arrays.stream(configured).mapToObj(RogueGameData::room).filter(RogueGameData::usable).toList();
                if (candidates.isEmpty()) return null;
                exact = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
            }
            RogueProgress.Room chosen = new RogueProgress.Room();
            chosen.siteId = site.SiteID; chosen.roomId = exact.RogueRoomID;
            var entrance = GameData.getMapEntranceExcelMap().get(exact.MapEntrance);
            var floor = GameData.getFloorInfo(entrance.getPlaneID(), entrance.getFloorID());
            for (int groupId : exact.GroupWithContent.keySet()) for (var info : floor.getGroups().get(groupId).getMonsterList()) {
                if (info.isIsDelete() || info.isIsClientOnly()) continue;
                var spawn = new RogueProgress.MonsterSpawn(); spawn.groupId = groupId; spawn.instId = info.getID(); spawn.monsterId = chooseMonster(exact.GroupWithContent.get(groupId));
                if (spawn.monsterId == 0) return null; chosen.monsters.add(spawn);
            }
            for (int next : site.NextSiteIDList) chosen.nextSites.add(next);
            run.rooms.add(chosen);
            if (site.IsStart) { if (run.startSiteId != 0) return null; run.startSiteId = site.SiteID; }
        }
        if (run.startSiteId == 0 || run.rooms.stream().anyMatch(row -> row.nextSites.stream().anyMatch(id -> run.room(id) == null))) return null;
        return run;
    }
    private static synchronized Map<Integer, int[]> pools() {
        if (roomPools != null) return roomPools;
        Map<Integer, int[]> result = new HashMap<>();
        try {
            Path custom = Path.of(LunarCore.getConfig().getDataDir(), "RogueMapGen.json");
            var input = Files.isRegularFile(custom) ? Files.newInputStream(custom) : RogueGameData.class.getResourceAsStream("/rogue4752/RogueMapGen.json");
            if (input == null) throw new IllegalStateException("Missing pinned Rogue room pools");
            try (var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                for (var entry : JsonParser.parseReader(reader).getAsJsonObject().entrySet()) {
                    List<Integer> ids = new ArrayList<>(); for (var id : entry.getValue().getAsJsonArray()) ids.add(id.getAsInt());
                    result.put(Integer.parseInt(entry.getKey()), ids.stream().mapToInt(Integer::intValue).toArray());
                }
            }
        } catch (Exception e) { throw new IllegalStateException("Could not load Rogue room pools", e); }
        roomPools = Map.copyOf(result); return roomPools;
    }
    @ResourceType(name = {"RogueAreaConfig.json"}, gameDataClass = RogueGameData.class)
    public static final class Area extends GameResource {
        public int RogueAreaID, AreaProgress, Difficulty, UnlockID;
        public Int2IntOpenHashMap ScoreMap = new Int2IntOpenHashMap();
        @Override public int getId() { return RogueAreaID; }
    }
    @ResourceType(name = {"RogueMap.json"}, gameDataClass = RogueGameData.class)
    public static final class Site extends GameResource {
        public int RogueMapID, SiteID;
        public boolean IsStart;
        public int[] NextSiteIDList = {}, LevelList = {};
        @Override public int getId() { return Math.addExact(Math.multiplyExact(RogueMapID, 1000), SiteID); }
    }
    @ResourceType(name = {"RogueRoom.json"}, gameDataClass = RogueGameData.class)
    public static final class Room extends GameResource {
        public int RogueRoomID, RogueRoomType, MapEntrance, GroupID;
        public Int2IntOpenHashMap GroupWithContent = new Int2IntOpenHashMap();
        @Override public int getId() { return RogueRoomID; }
    }
    @ResourceType(name = {"RogueMonster.json"}, gameDataClass = RogueGameData.class)
    public static final class Monster extends GameResource {
        public int RogueMonsterID, EventID, NpcMonsterID;
        public String MonsterDropType;
        @Override public int getId() { return RogueMonsterID; }
    }
    @ResourceType(name = {"RogueMonsterGroup.json"}, gameDataClass = RogueGameData.class)
    public static final class MonsterGroup extends GameResource {
        public int RogueMonsterGroupID, EliteGroup;
        public Map<Integer, Double> RogueMonsterListAndWeight = new HashMap<>();
        @Override public int getId() { return RogueMonsterGroupID; }
    }
    @ResourceType(name = {"RogueAeon.json"}, gameDataClass = RogueGameData.class)
    public static final class Aeon extends GameResource {
        public int AeonID, RogueBuffType, BattleEventBuffGroup, BattleEventEnhanceBuffGroup;
        @Override public int getId() { return AeonID; }
    }
    @ResourceType(name = {"RogueBuff.json"}, gameDataClass = RogueGameData.class)
    public static final class Buff extends GameResource {
        public int MazeBuffID, MazeBuffLevel, RogueBuffType, AeonID, RogueVersion, RogueBuffTag;
        public String BattleEventBuffType, RogueBuffCategory;
        @Override public int getId() { return Math.addExact(Math.multiplyExact(MazeBuffID, 100), MazeBuffLevel); }
    }
    @ResourceType(name = {"RogueBuffGroup.json"}, gameDataClass = RogueGameData.class)
    public static final class BuffGroup extends GameResource {
        @SerializedName(value = "RogueBuffGroupID", alternate = {"GMLOGNJAIGI"}) public int RogueBuffGroupID;
        @SerializedName(value = "RogueBuffList", alternate = {"HECJCAMDGNO"}) public int[] RogueBuffList = {};
        @Override public int getId() { return RogueBuffGroupID; }
    }
    @ResourceType(name = {"RogueManager.json"}, gameDataClass = RogueGameData.class)
    public static final class Season extends GameResource {
        public int ScheduleDataID, RogueSeason;
        public String BeginTime, EndTime;
        public int[] RogueAreaIDList = {};
        @Override public int getId() { return ScheduleDataID; }
        public long begin() { return time(BeginTime); }
        public long end() { return time(EndTime); }
        private static long time(String value) {
            try { return java.time.LocalDateTime.parse(value, java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")).toEpochSecond(java.time.ZoneOffset.ofHours(8)); }
            catch (RuntimeException e) { return 0; }
        }
    }
    @ResourceType(name = {"BattleEventData.json"}, gameDataClass = RogueGameData.class)
    public static final class BattleEvent extends GameResource {
        public int BattleEventID;
        public String Config;
        @Override public int getId() { return BattleEventID; }
    }
}
