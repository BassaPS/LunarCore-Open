package emu.lunarcore.game.rogue;

import com.google.gson.*;
import emu.lunarcore.LunarCore;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.rogue4752.RogueProtocol4752.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Full Classic Rogue curio catalog: preserves pinned debt curio 1060 and loads all 331 RogueMiracle / 147 RogueMiracleGroup entries. */
final class RogueCurios {
    private RogueCurios() {}
    private record Rule(int id, int group, int uses, int multiplier) {}
    record Result(int coin, List<RogueProgress.Curio> curios) {}

    private static final class Policy {
        static final List<Rule> RULES = loadRules();
        static final Set<Integer> ALL_MIRACLES = loadAllMiracles();
        static final Map<Integer, List<Integer>> GROUPS = loadGroups();

        private static List<Rule> loadRules() {
            try (var stream = RogueCurios.class.getResourceAsStream("/rogue4752/classic-curios-v1.json")) {
                if (stream == null) throw new IllegalStateException("Missing curio policy");
                var json = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                if (!"classic_debt_curio_v1".equals(json.get("policyId").getAsString())) throw new IllegalArgumentException("Unknown curio policy");
                var root = Path.of(LunarCore.getConfig().getResourceDir()).toAbsolutePath().normalize();
                for (var v : json.getAsJsonArray("sources")) {
                    var pin = v.getAsJsonObject();
                    var path = root.resolve(pin.get("path").getAsString()).normalize();
                    if (!path.startsWith(root) || !HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                            .digest(Files.readAllBytes(path))).equals(pin.get("sha256").getAsString())) throw new IllegalStateException("Curio resources differ");
                }
                var rules = new ArrayList<Rule>(); var ids = new HashSet<Integer>(); var groups = new HashSet<Integer>();
                for (var v : json.getAsJsonArray("rules")) {
                    var row = v.getAsJsonObject();
                    var r = new Rule(row.get("id").getAsInt(), row.get("group").getAsInt(), row.get("uses").getAsInt(), row.get("multiplier").getAsInt());
                    if (!"suppress_victory_fragments_then_multiply".equals(row.get("effect").getAsString()) || r.id <= 0 || r.group <= 0 || r.uses <= 0 || r.uses > 100 || r.multiplier < 2 || r.multiplier > 10 || !ids.add(r.id) || !groups.add(r.group)) throw new IllegalArgumentException("Invalid curio rule");
                    rules.add(r);
                }
                return List.copyOf(rules);
            } catch (Exception failure) { throw new IllegalStateException("Curio policy unavailable", failure); }
        }

        private static Set<Integer> loadAllMiracles() {
            var set = new LinkedHashSet<Integer>();
            for (var r : RULES) set.add(r.id);
            try {
                Path p = Path.of(LunarCore.getConfig().getResourceDir(), "ExcelOutput", "RogueMiracle.json");
                if (Files.isRegularFile(p)) {
                    var arr = JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonArray();
                    for (var el : arr) {
                        var obj = el.getAsJsonObject();
                        if (obj.has("MiracleID")) set.add(obj.get("MiracleID").getAsInt());
                    }
                }
            } catch (Exception ignored) {}
            return Set.copyOf(set);
        }

        private static Map<Integer, List<Integer>> loadGroups() {
            var map = new LinkedHashMap<Integer, List<Integer>>();
            try {
                Path p = Path.of(LunarCore.getConfig().getResourceDir(), "ExcelOutput", "RogueMiracleGroup.json");
                if (Files.isRegularFile(p)) {
                    var arr = JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonArray();
                    for (var el : arr) {
                        var obj = el.getAsJsonObject();
                        if (!obj.has("RogueMiracleGroupID") || !obj.has("MiracleWeight")) continue;
                        int gid = obj.get("RogueMiracleGroupID").getAsInt();
                        var list = new ArrayList<Integer>();
                        for (var entry : obj.getAsJsonObject("MiracleWeight").entrySet()) {
                            try {
                                int mid = Integer.parseInt(entry.getKey());
                                if (ALL_MIRACLES.contains(mid)) list.add(mid);
                            } catch (NumberFormatException ignored) {}
                        }
                        if (!list.isEmpty()) {
                            Collections.sort(list);
                            map.put(gid, List.copyOf(list));
                        }
                    }
                }
            } catch (Exception ignored) {}
            return Map.copyOf(map);
        }
    }

    static Set<Integer> allMiracleIds() { return Policy.ALL_MIRACLES; }

    private static Rule pinnedRule(int id) {
        return Policy.RULES.stream().filter(r -> r.id == id).findFirst().orElse(null);
    }

    private static Rule pinnedGroup(int group) {
        return Policy.RULES.stream().filter(r -> r.group == group).findFirst().orElse(null);
    }

    static List<RogueProgress.Curio> copy(List<RogueProgress.Curio> source) {
        var result = new ArrayList<RogueProgress.Curio>(); var ids = new HashSet<Integer>();
        if (source != null) for (var old : source) {
            if (old == null || !ids.add(old.id)) throw new IllegalArgumentException("Duplicate curio");
            var r = pinnedRule(old.id);
            if (r != null) {
                if (old.policyVersion != 1 || old.totalCount != r.uses || old.useCount < 0 || old.useCount > old.totalCount) throw new IllegalArgumentException("Invalid curio state");
            } else {
                if (!Policy.ALL_MIRACLES.contains(old.id) || old.totalCount < 0 || old.useCount < 0 || (old.totalCount > 0 && old.useCount > old.totalCount)) throw new IllegalArgumentException("Unsupported curio");
            }
            var next = new RogueProgress.Curio();
            next.id = old.id; next.policyVersion = old.policyVersion; next.totalCount = old.totalCount; next.useCount = old.useCount;
            result.add(next);
        }
        return result;
    }

    static int grantDirect(List<RogueProgress.Curio> curios, int miracleId) {
        if (!Policy.ALL_MIRACLES.contains(miracleId) || curios.stream().anyMatch(x -> x.id == miracleId)) return 0;
        var pinned = pinnedRule(miracleId);
        var value = new RogueProgress.Curio();
        value.id = miracleId;
        if (pinned != null) { value.policyVersion = 1; value.totalCount = pinned.uses; }
        else { value.policyVersion = 2; value.totalCount = 1; }
        curios.add(value);
        return miracleId;
    }

    static void grant(List<RogueProgress.Curio> curios, int group, int count) {
        var pinned = pinnedGroup(group);
        if (pinned != null) {
            if (count != 1 || curios.stream().anyMatch(x -> x.id == pinned.id)) throw new IllegalArgumentException("Curio already owned or invalid count");
            var value = new RogueProgress.Curio(); value.id = pinned.id; value.policyVersion = 1; value.totalCount = pinned.uses; curios.add(value);
            return;
        }
        if (count <= 0 || count > 5) throw new IllegalArgumentException("Invalid curio grant count");
        List<Integer> pool = Policy.GROUPS.get(group);
        if (pool == null) {
            if (Policy.ALL_MIRACLES.contains(group)) pool = List.of(group);
            else throw new IllegalArgumentException("Unsupported curio group");
        }
        var candidates = new ArrayList<>(pool.stream().filter(mid -> curios.stream().noneMatch(c -> c.id == mid)).toList());
        if (candidates.isEmpty()) throw new IllegalArgumentException("No unowned curio in group");
        Collections.shuffle(candidates);
        int granted = 0;
        for (int mid : candidates) {
            if (grantDirect(curios, mid) > 0 && ++granted >= count) break;
        }
        if (granted == 0) throw new IllegalArgumentException("Curio grant failed");
    }

    /** Destruction is a state transition; its wallet effect can happen only once. */
    static int destroy(List<RogueProgress.Curio> curios, int group, int count, int coin) {
        var pinned = pinnedGroup(group);
        if (pinned != null) {
            if (count != 0) throw new IllegalArgumentException("Unsupported curio destruction count");
            var value = curios.stream().filter(x -> x.id == pinned.id && x.useCount < x.totalCount).findFirst().orElseThrow(() -> new IllegalArgumentException("No active curio to destroy"));
            int result = Math.multiplyExact(coin, pinned.multiplier);
            value.useCount = value.totalCount;
            return result;
        }
        List<Integer> groupIds = Policy.GROUPS.get(group);
        int destroyed = 0;
        int result = coin;
        for (var value : curios) {
            if (value.useCount >= value.totalCount && value.totalCount > 0) continue;
            if (group != 0 && groupIds != null && !groupIds.contains(value.id)) continue;
            var pr = pinnedRule(value.id);
            if (pr != null) result = Math.multiplyExact(result, pr.multiplier);
            value.useCount = Math.max(1, value.totalCount);
            if (value.totalCount == 0) value.totalCount = 1;
            destroyed++;
            if (count > 0 && destroyed >= count) break;
        }
        if (destroyed == 0) throw new IllegalArgumentException("No active curio to destroy");
        return result;
    }

    /** Repair broken curios belonging to the group (group==0 repairs any broken curio; count==0 repairs all). */
    static void repair(List<RogueProgress.Curio> curios, int group, int count) {
        if (count < 0) throw new IllegalArgumentException("Invalid curio repair count");
        var pinned = pinnedGroup(group);
        List<Integer> groupIds = pinned != null ? List.of(pinned.id) : Policy.GROUPS.get(group);
        if (group != 0 && groupIds == null) throw new IllegalArgumentException("Unsupported repair group");
        int repaired = 0;
        for (var value : curios) {
            if (groupIds != null && !groupIds.contains(value.id)) continue;
            if (value.totalCount > 0 && value.useCount >= value.totalCount) {
                value.useCount = 0; repaired++;
                if (count > 0 && repaired >= count) break;
            }
        }
        if (repaired == 0) throw new IllegalArgumentException("No broken curio to repair");
    }

    /** Remove curios belonging to the group (group==0 removes any owned curio). */
    static void remove(List<RogueProgress.Curio> curios, int group, int count) {
        if (count <= 0) throw new IllegalArgumentException("Invalid curio removal count");
        var pinned = pinnedGroup(group);
        List<Integer> groupIds = pinned != null ? List.of(pinned.id) : Policy.GROUPS.get(group);
        if (group != 0 && groupIds == null) throw new IllegalArgumentException("Unsupported removal group");
        int removed = 0;
        for (var it = curios.iterator(); it.hasNext() && removed < count; ) {
            var curio = it.next();
            if (groupIds == null || groupIds.contains(curio.id)) { it.remove(); removed++; }
        }
        if (removed < count) throw new IllegalArgumentException("Insufficient curios to remove");
    }

    /** One accepted victory, independent of enemy count. Caller owns the durable battle/defeat receipt. */
    static Result victory(RogueProgress.Run run, int baseFragments) {
        if (baseFragments < 0 || run.coin < 0) throw new IllegalArgumentException("Invalid curio wallet");
        var curios = copy(run.curios); boolean suppressed = false; int coin = run.coin;
        for (var curio : curios) {
            var r = pinnedRule(curio.id);
            if (r != null && curio.useCount < curio.totalCount) {
                suppressed = true; curio.useCount++;
                if (curio.useCount == curio.totalCount) coin = Math.multiplyExact(coin, r.multiplier);
            }
        }
        return new Result(suppressed ? coin : Math.addExact(coin, baseFragments), curios);
    }

    static KOFMGCNIMIN item(RogueProgress.Curio value) {
        return KOFMGCNIMIN.newInstance().setLJCEOGPOGBE(value.id).setDGGCFDKJDPO(value.useCount).setTotalCount(value.totalCount);
    }

    static void publish(Player player, RogueProgress.Run run, List<RogueProgress.Curio> before) {
        var discovered = player.getRogueProgress().discoveredMiracles;
        for (var value : run.curios) {
            if (discovered != null && !discovered.contains(value.id)) discovered.add(value.id);
            var old = before == null ? null : before.stream().filter(x -> x.id == value.id).findFirst().orElse(null);
            if (old == null) send(player, run, PKHKEEKIODC.newInstance().setGPJJMPCMAAA(IOMEMIEAPJO.newInstance().setMiracle(item(value))));
            if (value.totalCount > 0 && value.useCount == value.totalCount && (old == null || old.useCount < old.totalCount))
                send(player, run, PKHKEEKIODC.newInstance().setFLGGFGCIGNJ(CKEOMFNPKPO.newInstance().setMiracle(item(value))));
            else if (old != null && old.useCount != value.useCount)
                send(player, run, PKHKEEKIODC.newInstance().setKDJBDMLDMHG(LHKNCMFEPFK.newInstance().setMiracle(item(value))));
        }
    }

    private static void send(Player player, RogueProgress.Run run, PKHKEEKIODC detail) {
        var result = SyncRogueCommonActionResultScNotify.newInstance().setDLOJFEEHLIJ(101).setDisplayTypeValue(2);
        result.addCLGGKLNPLCK(MAOKMPOELCO.newInstance().setSourceValue(0).setQueuePosition(run.actionSeq).setDetail(detail));
        player.sendPacket(NativeRogue4752.packet(5698, result));
    }
}
