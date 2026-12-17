package emu.lunarcore.game.rogue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.*;
import com.google.gson.*;
import emu.lunarcore.LunarCore;

/** A versioned, resource-checked story route; unsupported occurrences remain unsupported. */
final class RogueStoryCatalog {
    static final String POLICY = "pinned_classic_story_104_v1";
    record Route(int roomId, int entrance, int group) {}
    record Story(List<Route> routes, int npc, int instance, int progress, int event) {
        boolean matches(RogueGameData.Room room, int groupId, int instanceId) {
            return room != null && room.RogueRoomType == 4 && instanceId == instance && room.GroupWithContent.get(groupId) == npc
                && routes.stream().anyMatch(route -> route.roomId == room.RogueRoomID && route.entrance == room.MapEntrance && route.group == groupId);
        }
    }
    private static final Map<Path, Optional<Story>> CACHE = new HashMap<>();
    private RogueStoryCatalog() {}
    static Story get() {
        var root = Path.of(LunarCore.getConfig().getResourceDir()).toAbsolutePath().normalize();
        synchronized (CACHE) { return CACHE.computeIfAbsent(root, RogueStoryCatalog::load).orElse(null); }
    }
    private static JsonObject bundled(String path, String sha) throws Exception {
        try (var stream = RogueStoryCatalog.class.getResourceAsStream(path)) {
            if (stream == null) throw new IOException("Missing story supplement " + path);
            byte[] bytes = stream.readAllBytes();
            if (sha != null && !HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)).equals(sha))
                throw new IOException("Story supplement version differs");
            return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
    private static Optional<Story> load(Path root) {
        try {
            var rules = bundled("/rogue4752/classic-story-encounters-v1.json", null);
            if (!POLICY.equals(rules.get("policyId").getAsString()) || rules.get("roomType").getAsInt() != 4
                    || rules.get("visualNpcId").getAsInt() != 3013) throw new IOException("Invalid story policy");
            var neutral = rules.getAsJsonObject("neutralEvent");
            if (neutral.has("RogueEffectType") || !neutral.getAsJsonArray("RogueEffectParamList").isEmpty()
                    || !neutral.getAsJsonArray("CostParamList").isEmpty() || !neutral.getAsJsonArray("ConditionIDList").isEmpty())
                throw new IOException("Story requires an unimplemented effect");
            var graph = bundled(rules.get("graphResource").getAsString(), rules.get("graphSha256").getAsString());
            var tasks = graph.getAsJsonArray("OnStartSequece").get(0).getAsJsonObject().getAsJsonArray("TaskList");
            var expected = List.of("RPG.GameCore.WaitRogueFinishDialogue", "RPG.GameCore.SetAllRogueDoorState", "RPG.GameCore.SetRogueRoomFinish");
            if (tasks.size() != expected.size()) throw new IOException("Unknown story completion graph");
            for (int i = 0; i < tasks.size(); i++) if (!expected.get(i).equals(tasks.get(i).getAsJsonObject().get("$type").getAsString()))
                throw new IOException("Unknown story completion task");
            var npc = checked(root, rules, "npc");
            var act = checked(root, rules, "act");
            if (!"Story".equals(npc.get("DialogueType").getAsString())) throw new IOException("Not a story NPC");
            var routes = new ArrayList<Route>(); var roomIds = new HashSet<Integer>();
            for (var value : rules.getAsJsonArray("routes")) {
                var route = value.getAsJsonObject(); var group = checked(root, route, "group");
                var actors = group.getAsJsonArray("NPCList");
                if (!group.getAsJsonArray("MonsterList").isEmpty() || actors.size() != 1
                        || actors.get(0).getAsJsonObject().get("NPCID").getAsInt() != rules.get("visualNpcId").getAsInt()
                        || actors.get(0).getAsJsonObject().get("ID").getAsInt() != rules.get("instId").getAsInt()
                        || !"Config/Level/Maze/MazeRogue/Maze_Rogue_Group_EventRoom.json".equals(group.get("LevelGraph").getAsString()))
                    throw new IOException("Story room contract differs");
                int room = route.get("roomId").getAsInt();
                if (!roomIds.add(room)) throw new IOException("Duplicate story room");
                routes.add(new Route(room, route.get("mapEntrance").getAsInt(), route.get("groupId").getAsInt()));
            }
            if (routes.isEmpty()) throw new IOException("Missing story rooms");
            int progress = rules.get("progress").getAsInt(); boolean branchMatches = false;
            for (var row : npc.getAsJsonArray("DialogueList")) {
                var branch = row.getAsJsonObject();
                if (branch.get("DialogueProgress").getAsInt() == progress && rules.get("actPath").getAsString().equals(branch.get("DialoguePath").getAsString())) branchMatches = true;
            }
            var events = new TreeSet<Integer>(); collectEvents(act, events);
            int event = neutral.get("EventID").getAsInt();
            if (!branchMatches || !events.equals(Set.of(event))) throw new IOException("Story event contract differs");
            return Optional.of(new Story(List.copyOf(routes), rules.get("npcConfigId").getAsInt(), rules.get("instId").getAsInt(), progress, event));
        } catch (Exception unavailable) { LunarCore.getLogger().warn("Classic story policy unavailable: {}", unavailable.getMessage()); }
        return Optional.empty();
    }
    private static JsonObject checked(Path root, JsonObject rules, String key) throws IOException {
        return RogueDialogueService.checkedResource(root, rules.get(key + "Path").getAsString(), rules.get(key + "Sha256").getAsString());
    }
    private static void collectEvents(JsonElement value, Set<Integer> events) throws IOException {
        if (value.isJsonArray()) for (var child : value.getAsJsonArray()) collectEvents(child, events);
        else if (value.isJsonObject()) {
            var row = value.getAsJsonObject();
            if (row.has("$type") && "RPG.GameCore.TriggerDialogueEvent".equals(row.get("$type").getAsString())) events.add(row.get("DialogueEventID").getAsInt());
            if (row.has("RogueOptionID") && row.get("RogueOptionID").getAsInt() != 0) throw new IOException("Story has an unsupported costed option");
            for (var child : row.entrySet()) collectEvents(child.getValue(), events);
        }
    }
}
