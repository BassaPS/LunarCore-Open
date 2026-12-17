package emu.lunarcore.game.challenge.tierce;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import com.google.gson.annotations.SerializedName;
import com.google.gson.JsonParser;
import emu.lunarcore.LunarCore;
import emu.lunarcore.GameConstants;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.ResourceLoader;
import emu.lunarcore.data.common.ExcelMonsterParam;
import emu.lunarcore.data.excel.ChallengeExcel;
import emu.lunarcore.game.challenge.ChallengeType;

/** Current typed resource keys match the pinned M7H reader; tables are cached once. */
public final class ChallengeTierceGameData {
    private ChallengeTierceGameData() {}
    private static final class Tables {
        static final Map<Integer, Row> ROWS = load();
        private static Map<Integer, Row> load() {
            var rows = new TreeMap<Integer, Row>();
            try {
                for (String name : List.of("ChallengeMazeTierce.json", "ChallengeStoryMazeTierce.json", "ChallengeBossMazeTierce.json")) {
                    var path = Path.of(LunarCore.getConfig().getResourceDir(), "ExcelOutput", name);
                    for (var row : ResourceLoader.getGson().fromJson(JsonParser.parseString(Files.readString(path)), Row[].class)) {
                        if (row.id <= 0 || rows.putIfAbsent(row.id, row) != null) throw new IOException("Invalid or duplicate Tierce ID");
                    }
                }
                return Collections.unmodifiableMap(rows);
            } catch (IOException | RuntimeException error) {
                LunarCore.getLogger().warn("Tierce resources unavailable: {}", error.getClass().getSimpleName());
                return Map.of();
            }
        }
    }
    public static Collection<Row> rows() { return Tables.ROWS.values(); }
    public static Row row(int id) { return Tables.ROWS.get(id); }
    public static Plan resolve(int id) {
        var row = row(id); var pre = row == null ? null : GameData.getChallengeExcelMap().get(row.preId);
        if (pre == null || row.countDown < 0 || row.configs == null || row.npcs == null || row.events == null
                || row.configs.length == 0 || row.configs.length != row.npcs.length || row.configs.length != row.events.length) return null;
        var stages = new ArrayList<Node>();
        stages.add(node(pre.getMapEntranceID(), pre.getMazeGroupID1(), pre.getChallengeMonsters1()));
        stages.add(node(pre.getMapEntranceID2() != 0 ? pre.getMapEntranceID2() : pre.getMapEntranceID(), pre.getMazeGroupID2(), pre.getChallengeMonsters2()));
        var third = new TreeMap<Integer, ExcelMonsterParam>();
        for (int i = 0; i < row.configs.length && row.configs[i] != 0; i++)
            if (third.putIfAbsent(row.configs[i], new ExcelMonsterParam(row.configs[i], row.npcs[i], row.events[i])) != null) return null;
        stages.add(node(row.entrance, row.group, third));
        if (stages.stream().anyMatch(Objects::isNull)) return null;
        return new Plan(row, pre, List.copyOf(stages));
    }
    private static Node node(int entryId, int declaredGroup, Map<Integer, ExcelMonsterParam> monsters) {
        if (monsters == null || monsters.isEmpty()) return null;
        var entry = GameData.getMapEntranceExcelMap().get(entryId);
        var floor = entry == null ? null : GameData.getFloorInfo(entry.getPlaneID(), entry.getFloorID());
        if (floor == null) return null;
        int groupId = declaredGroup;
        if (!floor.getGroups().containsKey(groupId)) {
            // Pinned AS compatibility: locate the configured spots, never choose an unrelated first group.
            var matches = floor.getGroups().values().stream().filter(group -> monsters.keySet().stream().allMatch(id -> group.getMonsterList().stream().anyMatch(m -> m.getID() == id))).toList();
            if (matches.size() != 1) return null;
            groupId = matches.getFirst().getId();
        }
        var group = floor.getGroups().get(groupId);
        for (var monster : monsters.values())
            if (!GameData.getNpcMonsterExcelMap().containsKey(monster.getNpcMonsterId()) || !GameData.getStageExcelMap().containsKey(monster.getEventId())
                    || group.getMonsterList().stream().noneMatch(info -> info.getID() == monster.getConfigId())) return null;
        return new Node(entryId, entry.getPlaneID(), entry.getFloorID(), groupId, Map.copyOf(monsters));
    }
    public record Node(int entry, int plane, int floor, int group, Map<Integer, ExcelMonsterParam> monsters) {}
    public record Plan(Row row, ChallengeExcel pre, List<Node> nodes) {
        public ChallengeType type() { return pre.getType(); }
        public int lobby() { return switch (type()) { case STORY -> GameConstants.CHALLENGE_STORY_ENTRANCE; case BOSS -> GameConstants.CHALLENGE_BOSS_ENTRANCE; default -> GameConstants.CHALLENGE_ENTRANCE; }; }
    }
    public static final class Row {
        @SerializedName("PHFMCACHFIJ") public int id;
        @SerializedName("DLCKKJFMJOB") public int preId;
        @SerializedName("EMNJGCPDIFF") public int entrance;
        @SerializedName("PHOIICMCGIH") public int group;
        @SerializedName("MLMEGBLDFKE") public int[] configs;
        @SerializedName("JEBMBCLBIOI") public int[] npcs;
        @SerializedName("HFIAAGAKFMD") public int[] events;
        @SerializedName("GNOOAGPBNLD") public int countDown;
        @SerializedName("OGEOMCGNNMP") public int[] targets = {};
        @SerializedName("GNGENMHNLAH") public int tierceTarget;
        @SerializedName("IMCMJHAMMKK") public int rewardId;
    }
}
