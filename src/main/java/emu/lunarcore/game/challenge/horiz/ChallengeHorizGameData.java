package emu.lunarcore.game.challenge.horiz;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.annotations.SerializedName;

import emu.lunarcore.GameConstants;
import emu.lunarcore.LunarCore;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.ResourceLoader;
import emu.lunarcore.data.common.ExcelMonsterParam;

/** Lazy-loaded 4.8.51 ChallengeHoriz Excel tables and graph helpers. */
public final class ChallengeHorizGameData {
    private ChallengeHorizGameData() {}

    public static final int DEFAULT_AVATAR_ENERGY = 2;
    public static final int DEFAULT_INIT_BUFF_NUM = 1;
    public static final int DEFAULT_VARIABLE_BUFF_NUM = 4;
    public static final int DEFAULT_RESET_TIME = 3;
    public static final int DEFAULT_POWER_UP_BUFF_ID = 3035999;
    public static final int DEFAULT_LIMITED_BADGE_GOLD_NUM = 12;
    public static final int DEFAULT_PERMANENT_BADGE_COLOR_NUM = 12;
    public static final int DEFAULT_RETURN_ENTRANCE_ID = 2058103;
    public static final int DEFAULT_FRIEND_HELP_MAX = 20;

    private static final class Tables {
        static final Data DATA = load();

        private static Data load() {
            var groups = new TreeMap<Integer, GroupRow>();
            var hardGroups = new TreeMap<Integer, HardGroupRow>();
            var maps = new TreeMap<Integer, MapRow>();
            var structures = new TreeMap<Integer, Map<Integer, StructureNode>>();
            var mazes = new TreeMap<Integer, MazeRow>();
            var rewardLines = new TreeMap<Integer, List<RewardLineRow>>();
            var dutyBuffs = new HashMap<String, Map<Integer, Integer>>();
            var enhanceBuffs = new HashMap<String, Map<Integer, Integer>>();
            var avatarTags = new HashMap<Integer, String>();
            var targets = new HashMap<Integer, BattleTargetRow>();
            var consts = new Consts();

            try {
                Path excelDir = Path.of(LunarCore.getConfig().getResourceDir(), "ExcelOutput");
                var gson = ResourceLoader.getGson();

                for (var g : readArray(excelDir, "ChallengeHorizGroupConfig.json", GroupRow[].class, gson)) {
                    if (g != null && g.groupId > 0) groups.put(g.groupId, g);
                }
                for (var h : readArray(excelDir, "ChallengeHorizHardGroup.json", HardGroupRow[].class, gson)) {
                    if (h != null && h.hardGroupId > 0) hardGroups.put(h.hardGroupId, h);
                }
                for (var m : readArray(excelDir, "ChallengeHorizMapData.json", MapRow[].class, gson)) {
                    if (m != null && m.mapId > 0) maps.put(m.mapId, m);
                }
                for (var s : readArray(excelDir, "ChallengeHorizStructure.json", StructureNode[].class, gson)) {
                    if (s != null && s.structureId > 0 && s.nodeId > 0) {
                        structures.computeIfAbsent(s.structureId, k -> new TreeMap<>()).put(s.nodeId, s);
                    }
                }
                for (var mz : readArray(excelDir, "ChallengeHorizMazeConfig.json", MazeRow[].class, gson)) {
                    if (mz != null && mz.mazeId > 0) mazes.put(mz.mazeId, mz);
                }
                for (var r : readArray(excelDir, "ChallengeHorizRewardLine.json", RewardLineRow[].class, gson)) {
                    if (r != null && r.rewardLineGroupId > 0 && r.starCount > 0) {
                        rewardLines.computeIfAbsent(r.rewardLineGroupId, k -> new ArrayList<>()).add(r);
                    }
                }
                for (var list : rewardLines.values()) {
                    list.sort(Comparator.comparingInt(a -> a.starCount));
                }
                for (var b : readArray(excelDir, "ChallengeHorizBuffData.json", BuffRow[].class, gson)) {
                    if (b != null && b.avatarTag != null && b.level > 0 && b.mazeBuffId > 0) {
                        dutyBuffs.computeIfAbsent(b.avatarTag, k -> new TreeMap<>()).put(b.level, b.mazeBuffId);
                    }
                }
                for (var e : readArray(excelDir, "ChallengeHorizEnhanceData.json", BuffRow[].class, gson)) {
                    if (e != null && e.avatarTag != null && e.level > 0 && e.mazeBuffId > 0) {
                        enhanceBuffs.computeIfAbsent(e.avatarTag, k -> new TreeMap<>()).put(e.level, e.mazeBuffId);
                    }
                }
                for (var t : readArray(excelDir, "AvatarRecommendTag.json", AvatarTagRow[].class, gson)) {
                    if (t != null && t.avatarId > 0 && t.avatarType != null) {
                        avatarTags.put(t.avatarId, t.avatarType);
                    }
                }
                // Load BattleTargetConfig entries referenced by ChallengeHorizMazeConfig
                var neededTargets = new HashSet<Integer>();
                for (var mz : mazes.values()) {
                    if (mz.regularTargetId > 0) neededTargets.add(mz.regularTargetId);
                    if (mz.colorTargetId > 0) neededTargets.add(mz.colorTargetId);
                }
                if (!neededTargets.isEmpty()) {
                    Path btPath = excelDir.resolve("BattleTargetConfig.json");
                    if (Files.exists(btPath)) {
                        for (var bt : gson.fromJson(JsonParser.parseString(Files.readString(btPath)), BattleTargetRow[].class)) {
                            if (bt != null && neededTargets.contains(bt.id)) {
                                targets.put(bt.id, bt);
                            }
                        }
                    }
                }
                // Load ConstValueClient constants
                Path cvPath = excelDir.resolve("ConstValueClient.json");
                if (Files.exists(cvPath)) {
                    for (JsonElement el : JsonParser.parseString(Files.readString(cvPath)).getAsJsonArray()) {
                        if (!el.isJsonObject()) continue;
                        var obj = el.getAsJsonObject();
                        if (!obj.has("ConstValueName") || !obj.has("Value")) continue;
                        String name = obj.get("ConstValueName").getAsString();
                        if (!name.startsWith("ChallengeHoriz_")) continue;
                        var valObj = obj.getAsJsonObject("Value");
                        if (valObj == null || !valObj.has("Value")) continue;
                        String raw = valObj.get("Value").getAsString();
                        int parsed = parseIntOrDefault(raw, -1);
                        if (parsed < 0) continue;
                        switch (name) {
                            case "ChallengeHoriz_AvatarEnergy" -> consts.avatarEnergy = parsed;
                            case "ChallengeHoriz_InitBuffNum" -> consts.initBuffNum = parsed;
                            case "ChallengeHoriz_CharacterVariable_BuffNum" -> consts.variableBuffNum = parsed;
                            case "ChallengeHoriz_AvatarBuild_ResetTime" -> consts.resetTime = parsed;
                            case "ChallengeHoriz_PowerUp_BuffID" -> consts.powerUpBuffId = parsed;
                            case "ChallengeHoriz_LimitedTime_BadgeID_GoldNum" -> consts.limitedBadgeGoldNum = parsed;
                            case "ChallengeHoriz_Permanent_BadgeID_ColorNum" -> consts.permanentBadgeColorNum = parsed;
                            case "ChallengeHoriz_Return_Entrance_ID" -> consts.returnEntranceId = parsed;
                            case "ChallengeHoriz_FriendHelp_Max" -> consts.friendHelpMax = parsed;
                            default -> {}
                        }
                    }
                }
                LunarCore.getLogger().info(
                        "Loaded ChallengeHoriz tables: groups={}, hardGroups={}, maps={}, mazes={}, rewardLines={}, avatarTags={}",
                        groups.size(), hardGroups.size(), maps.size(), mazes.size(), rewardLines.size(), avatarTags.size());
            } catch (IOException | RuntimeException e) {
                LunarCore.getLogger().warn("ChallengeHoriz resources unavailable: {}", e.getMessage());
            }
            return new Data(
                    Collections.unmodifiableMap(groups),
                    Collections.unmodifiableMap(hardGroups),
                    Collections.unmodifiableMap(maps),
                    Collections.unmodifiableMap(structures),
                    Collections.unmodifiableMap(mazes),
                    Collections.unmodifiableMap(rewardLines),
                    Collections.unmodifiableMap(dutyBuffs),
                    Collections.unmodifiableMap(enhanceBuffs),
                    Collections.unmodifiableMap(avatarTags),
                    Collections.unmodifiableMap(targets),
                    consts);
        }

        private static <T> T[] readArray(Path dir, String name, Class<T[]> type, com.google.gson.Gson gson) throws IOException {
            Path p = dir.resolve(name);
            if (!Files.exists(p)) return gson.fromJson("[]", type);
            T[] arr = gson.fromJson(JsonParser.parseString(Files.readString(p)), type);
            return arr == null ? gson.fromJson("[]", type) : arr;
        }

        private static int parseIntOrDefault(String s, int fallback) {
            try {
                return Integer.parseInt(s.trim());
            } catch (Exception e) {
                return fallback;
            }
        }
    }

    public record Data(
            Map<Integer, GroupRow> groups,
            Map<Integer, HardGroupRow> hardGroups,
            Map<Integer, MapRow> maps,
            Map<Integer, Map<Integer, StructureNode>> structures,
            Map<Integer, MazeRow> mazes,
            Map<Integer, List<RewardLineRow>> rewardLines,
            Map<String, Map<Integer, Integer>> dutyBuffs,
            Map<String, Map<Integer, Integer>> enhanceBuffs,
            Map<Integer, String> avatarTags,
            Map<Integer, BattleTargetRow> targets,
            Consts consts) {}

    public static Data data() { return Tables.DATA; }
    public static Consts consts() { return Tables.DATA.consts(); }
    public static Collection<GroupRow> groups() { return Tables.DATA.groups().values(); }
    public static GroupRow group(int groupId) { return Tables.DATA.groups().get(groupId); }
    public static GroupRow defaultGroup() {
        return Tables.DATA.groups().values().stream().findFirst().orElse(null);
    }
    public static HardGroupRow hardGroup(int hardGroupId) { return Tables.DATA.hardGroups().get(hardGroupId); }
    public static MapRow map(int mapId) { return Tables.DATA.maps().get(mapId); }
    public static MazeRow maze(int mazeId) { return Tables.DATA.mazes().get(mazeId); }
    public static BattleTargetRow target(int targetId) { return Tables.DATA.targets().get(targetId); }

    /** Resolves either a direct mapId (101..104) or a hardGroupId (1..4) within a group. */
    public static MapRow resolveMap(GroupRow group, int mapOrHardId) {
        if (group == null) return null;
        MapRow direct = Tables.DATA.maps().get(mapOrHardId);
        if (direct != null && containsInt(group.mapIds, direct.mapId)) return direct;
        for (int candidateMapId : group.mapIds) {
            MapRow candidate = Tables.DATA.maps().get(candidateMapId);
            if (candidate != null && candidate.hardGroupId == mapOrHardId) return candidate;
        }
        return null;
    }

    public static Map<Integer, StructureNode> structure(int structureId) {
        return Tables.DATA.structures().getOrDefault(structureId, Map.of());
    }

    /** Resolves a 1-based nodeId (LCHLDHNIILN) or mazeId into a canonical 1-based nodeId on the map. */
    public static int resolveNodeId(MapRow map, int nodeOrMazeId) {
        if (map == null || map.mazeIds == null) return 0;
        if (nodeOrMazeId >= 1 && nodeOrMazeId <= map.mazeIds.length) return nodeOrMazeId;
        for (int i = 0; i < map.mazeIds.length; i++) {
            if (map.mazeIds[i] == nodeOrMazeId) return i + 1;
        }
        return 0;
    }

    public static MazeRow resolveMaze(MapRow map, int nodeId) {
        if (map == null || map.mazeIds == null || nodeId < 1 || nodeId > map.mazeIds.length) return null;
        return Tables.DATA.mazes().get(map.mazeIds[nodeId - 1]);
    }

    public static List<RewardLineRow> rewardLine(int rewardLineGroupId) {
        return Tables.DATA.rewardLines().getOrDefault(rewardLineGroupId, List.of());
    }

    public static String avatarTag(int avatarId) {
        String tag = Tables.DATA.avatarTags().get(avatarId);
        if (tag != null && !tag.isEmpty()) return tag;
        var mp = GameData.getMultiplePathAvatarExcelMap().get(avatarId);
        if (mp != null) {
            tag = Tables.DATA.avatarTags().get(mp.getBaseAvatarID());
            if (tag != null && !tag.isEmpty()) return tag;
        }
        // Fallback based on AvatarExcel path if missing from AvatarRecommendTag
        var excel = GameData.getAvatarExcelMap().get(avatarId);
        if (excel == null && mp != null) excel = GameData.getAvatarExcelMap().get(mp.getBaseAvatarID());
        if (excel != null && excel.getAvatarBaseType() != null) {
            return switch (excel.getAvatarBaseType()) {
                case Priest, Knight -> "Healer";
                case Shaman, Warlock -> "Assist";
                default -> "DPS";
            };
        }
        return "DPS";
    }

    public static int dutyBuffId(String tag, int count) {
        if (tag == null || count <= 0) return 0;
        var levels = Tables.DATA.dutyBuffs().get(tag);
        if (levels == null || levels.isEmpty()) return 0;
        int best = 0;
        for (var e : levels.entrySet()) {
            if (e.getKey() <= count) best = e.getValue();
        }
        return best;
    }

    public static int enhanceBuffId(String tag, int count) {
        if (tag == null || count <= 0) return 0;
        var levels = Tables.DATA.enhanceBuffs().get(tag);
        if (levels == null || levels.isEmpty()) return 0;
        int best = 0;
        for (var e : levels.entrySet()) {
            if (e.getKey() <= count) best = e.getValue();
        }
        return best;
    }

    /** Returns all nodeIds to clear when rolling back {@code roots}: includes roots plus any cleared downstream nodes that lose all cleared predecessors. */
    public static Set<Integer> collectDescendants(MapRow map, Collection<Integer> roots) {
        return collectRollbackCascade(map, roots, null);
    }

    public static Set<Integer> collectRollbackCascade(MapRow map, Collection<Integer> roots, Set<Integer> clearedNodeIds) {
        var result = new LinkedHashSet<Integer>();
        if (map == null || roots == null || roots.isEmpty()) return result;
        var nodes = structure(map.structureId);
        for (int r : roots) {
            int nid = resolveNodeId(map, r);
            if (nid > 0) result.add(nid);
        }
        var remainingCleared = new LinkedHashSet<Integer>();
        if (clearedNodeIds != null) {
            for (int c : clearedNodeIds) {
                if (!result.contains(c)) remainingCleared.add(c);
            }
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (var sn : nodes.values()) {
                if (result.contains(sn.nodeId) || sn.prevNodes == null || sn.prevNodes.length == 0) continue;
                boolean dependsOnRemoved = false;
                boolean hasRemainingPrev = false;
                for (int prev : sn.prevNodes) {
                    if (result.contains(prev)) dependsOnRemoved = true;
                    else if (clearedNodeIds == null || remainingCleared.contains(prev)) hasRemainingPrev = true;
                }
                if (dependsOnRemoved && (clearedNodeIds == null || !hasRemainingPrev)) {
                    result.add(sn.nodeId);
                    remainingCleared.remove(sn.nodeId);
                    changed = true;
                }
            }
        }
        return result;
    }

    /** ChallengeHoriz branching nodes (e.g. node 9 with prevNodes=[7, 8]) unlock when ANY predecessor is cleared. */
    public static boolean arePrerequisitesSatisfied(MapRow map, int nodeId, Set<Integer> clearedNodeIds) {
        if (map == null) return false;
        var sn = structure(map.structureId).get(nodeId);
        if (sn == null || sn.prevNodes == null || sn.prevNodes.length == 0) return true;
        for (int prev : sn.prevNodes) {
            if (clearedNodeIds.contains(prev)) return true;
        }
        return false;
    }

    public static boolean isBossNode(MapRow map, int nodeId) {
        if (map == null) return false;
        var sn = structure(map.structureId).get(nodeId);
        return sn != null && "BPAJHNDPGKG".equals(sn.nodeType);
    }

    public static boolean isEliteOrBossNode(MapRow map, int nodeId) {
        if (map == null) return false;
        var sn = structure(map.structureId).get(nodeId);
        return sn != null && ("LONAPEPCKGI".equals(sn.nodeType) || "BPAJHNDPGKG".equals(sn.nodeType));
    }

    public static Arena resolveArena(MazeRow maze) {
        if (maze == null) return null;
        var entry = GameData.getMapEntranceExcelMap().get(maze.entryId);
        if (entry == null) return null;
        var floor = GameData.getFloorInfo(entry.getPlaneID(), entry.getFloorID());
        if (floor == null) return null;
        int groupId = maze.groupId;
        var group = floor.getGroups().get(groupId);
        if (group == null) return null;
        var monsters = new LinkedHashMap<Integer, ExcelMonsterParam>();
        int count = Math.min(maze.configIds.length, Math.min(maze.npcMonsterIds.length, maze.stageIds.length));
        for (int i = 0; i < count; i++) {
            int cfg = maze.configIds[i];
            int npc = maze.npcMonsterIds[i];
            int stg = maze.stageIds[i];
            if (cfg <= 0 || npc <= 0 || stg <= 0) continue;
            if (!GameData.getNpcMonsterExcelMap().containsKey(npc) || !GameData.getStageExcelMap().containsKey(stg)) continue;
            monsters.put(cfg, new ExcelMonsterParam(cfg, npc, stg));
        }
        if (monsters.isEmpty()) return null;
        int lobbyEntry = consts().returnEntranceId > 0 && GameData.getMapEntranceExcelMap().containsKey(consts().returnEntranceId)
                ? consts().returnEntranceId
                : GameConstants.CHALLENGE_ENTRANCE;
        return new Arena(maze.entryId, entry.getPlaneID(), entry.getFloorID(), groupId, lobbyEntry, Map.copyOf(monsters));
    }

    private static boolean containsInt(int[] arr, int val) {
        if (arr == null) return false;
        for (int x : arr) if (x == val) return true;
        return false;
    }

    public record Arena(int entryId, int planeId, int floorId, int groupId, int lobbyEntryId, Map<Integer, ExcelMonsterParam> monsters) {}

    public static final class Consts {
        public int avatarEnergy = DEFAULT_AVATAR_ENERGY;
        public int initBuffNum = DEFAULT_INIT_BUFF_NUM;
        public int variableBuffNum = DEFAULT_VARIABLE_BUFF_NUM;
        public int resetTime = DEFAULT_RESET_TIME;
        public int powerUpBuffId = DEFAULT_POWER_UP_BUFF_ID;
        public int limitedBadgeGoldNum = DEFAULT_LIMITED_BADGE_GOLD_NUM;
        public int permanentBadgeColorNum = DEFAULT_PERMANENT_BADGE_COLOR_NUM;
        public int returnEntranceId = DEFAULT_RETURN_ENTRANCE_ID;
        public int friendHelpMax = DEFAULT_FRIEND_HELP_MAX;
    }

    public static final class GroupRow {
        @SerializedName("LLDCHLHNADA") public int groupId;
        @SerializedName("ILIEFFIGOKL") public int scheduleId;
        @SerializedName("GDMJIEDOGCM") public int[] mapIds = {};
        @SerializedName("EJHPHPGJBNO") public int regularRewardLineGroupId;
        @SerializedName("MDEIPDHPDKD") public int colorRewardLineGroupId;
        @SerializedName("NINHMMCFPHK") public int preMissionId;
        @SerializedName("PKBEDCHBPOJ") public int badgeId;
        @SerializedName("BDFLFENKMOP") public int[] featuredAvatars = {};
        @SerializedName("PBNEHHOBBFC") public int[] trialAvatarIds = {};
        @SerializedName("EMAGFIBLNCJ") public Map<String, Integer> openingAvatarMap = Map.of();
        @SerializedName("FAFKCEFPINB") public String[] themeElements = {};
        @SerializedName("BBHDFLJIHEJ") public String[] themePaths = {};
    }

    public static final class HardGroupRow {
        @SerializedName("GAMLABGFIEJ") public int hardGroupId;
        @SerializedName("DLEIFIGOPND") public int minSquadSize;
        @SerializedName("ICKLPDAOFJC") public int maxSquadSize;
        @SerializedName("IGHNJALJGML") public int regularStarGoal;
        @SerializedName("LBGCJDNJPMF") public int initEnhanceCount;
        @SerializedName("PAPFDHPLPOK") public int maxEnhanceCount;
        @SerializedName("HEEPAPJOOHK") public int isFinalDifficulty;
        @SerializedName("EGFCBIKEPGI") public int enemyLevel;
    }

    public static final class MapRow {
        @SerializedName("AHNBPKAGAIL") public int mapId;
        @SerializedName("GAMLABGFIEJ") public int hardGroupId;
        @SerializedName("PIDFLNEBGCA") public int structureId;
        @SerializedName("HGCCGMNKCCP") public int[] mazeIds = {};
    }

    public static final class StructureNode {
        @SerializedName("PIDFLNEBGCA") public int structureId;
        @SerializedName("LCHLDHNIILN") public int nodeId;
        @SerializedName("NPGMECCBABG") public int[] prevNodes = {};
        @SerializedName("CJCCMAACJDB") public String nodeType = "";
    }

    public static final class MazeRow {
        @SerializedName("PHFMCACHFIJ") public int mazeId;
        @SerializedName("MMEGCIGMALC") public int entryId;
        @SerializedName("OMBMBGBBBIO") public int groupId;
        @SerializedName("BBFLMPNEICC") public int[] configIds = {};
        @SerializedName("EIHMPOPOKHC") public int[] npcMonsterIds = {};
        @SerializedName("DGNOKHPNCFH") public int[] stageIds = {};
        @SerializedName("CABOJJEKNAH") public String battleType = "";
        @SerializedName("OGEOMCGNNMP") public int regularTargetId;
        @SerializedName("NLCNEDIOIEB") public int colorTargetId;
        @SerializedName("FOHHOOKJPIM") public int[] buffIds = {};
        @SerializedName("IHNIKAJPJPM") public int[] extraBuffIds = {};
    }

    public static final class RewardLineRow {
        @SerializedName("LLDCHLHNADA") public int rewardLineGroupId;
        @SerializedName("AEPNOLALLCB") public int starCount;
        @SerializedName("AEONKNDCDKN") public int rewardId;
    }

    public static final class BuffRow {
        @SerializedName("AvatarTag") public String avatarTag;
        @SerializedName("Level") public int level;
        @SerializedName("MazeBuffID") public int mazeBuffId;
    }

    public static final class AvatarTagRow {
        @SerializedName("AvatarID") public int avatarId;
        @SerializedName("AvatarType") public String avatarType;
        @SerializedName("BaseScore") public int baseScore;
        @SerializedName("RankScore") public int rankScore;
    }

    public static final class BattleTargetRow {
        @SerializedName("ID") public int id;
        @SerializedName("AbilityName") public String abilityName = "";
        @SerializedName("TargetParam") public int targetParam;
        @SerializedName("ParamType") public String paramType = "";
        @SerializedName("Type") public String type = "";
    }
}
