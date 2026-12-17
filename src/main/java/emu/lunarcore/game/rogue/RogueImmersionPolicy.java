package emu.lunarcore.game.rogue;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.inventory.GameItem;
import org.bson.types.ObjectId;

/** Pinned M7H quantity policy, restricted to the primary area's declared planar sets and rarities. */
public final class RogueImmersionPolicy {
    private RogueImmersionPolicy() {}
    public static final String ID = "m7h_planar_immersion_v1";
    private static final class Rules {
        static final JsonObject DATA = load();
        private static JsonObject load() {
            var stream = RogueImmersionPolicy.class.getResourceAsStream("/rogue4752/classic-immersion-m7h-v1.json");
            if (stream == null) throw new IllegalStateException("Missing immersion policy");
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                var data = JsonParser.parseReader(reader).getAsJsonObject();
                if (!ID.equals(data.get("policyId").getAsString()) || data.get("staminaCost").getAsInt() != 40
                        || data.get("keyItemId").getAsInt() != 33 || data.get("keyCost").getAsInt() != 1)
                    throw new IllegalArgumentException("Invalid immersion policy");
                return data;
            } catch (Exception error) { throw new IllegalStateException("Invalid immersion policy", error); }
        }
    }
    private static JsonObject area(int id) {
        for (var value : Rules.DATA.getAsJsonArray("areas"))
            if (value.getAsJsonObject().get("areaId").getAsInt() == id) return value.getAsJsonObject();
        return null;
    }
    public static boolean supports(int id) { return area(id) != null; }
    public static int staminaCost() { return Rules.DATA.get("staminaCost").getAsInt(); }
    public static int maxRunClaims() { return Rules.DATA.get("maxRunClaims").getAsInt(); }
    public static int roomCapacity(int roomType) {
        var value = Rules.DATA.getAsJsonObject("roomCapacity").get(Integer.toString(roomType));
        return value == null ? 0 : value.getAsInt();
    }
    public static int trailblazeExp(int areaId) { var row = area(areaId); return row == null ? 0 : row.get("trailblazeExp").getAsInt(); }

    public static List<RogueProgress.ImmersionRelic> plan(int areaId) {
        var row = area(areaId); if (row == null) throw new IllegalArgumentException("Unsupported immersion area");
        var sets = row.getAsJsonObject("sets");
        var counts = Rules.DATA.getAsJsonObject("rarityCounts").getAsJsonObject(row.get("worldLevel").getAsString());
        List<RogueProgress.ImmersionRelic> result = new ArrayList<>();
        for (int rarity = 5; rarity >= 2; rarity--) {
            var countRule = counts.getAsJsonArray(Integer.toString(rarity)); if (countRule == null) continue;
            List<Integer> pool = new ArrayList<>();
            for (var relic : GameData.getRelicExcelMap().values()) {
                if (relic.getType().getVal() != 5 && relic.getType().getVal() != 6) continue;
                var allowed = sets.getAsJsonArray(Integer.toString(relic.getSetId()));
                if (allowed == null) continue;
                var item = GameData.getItemExcelMap().get(relic.getId());
                if (item == null || item.getRarityNum() != rarity || item.getRelicExcel() == null) continue;
                boolean declared = false; for (var value : allowed) if (value.getAsInt() == rarity) declared = true;
                if (declared) pool.add(relic.getId());
            }
            pool.sort(Integer::compareTo);
            if (pool.isEmpty()) throw new IllegalStateException("Missing configured immersion relic pool: " + areaId + "/" + rarity);
            int count = countRule.get(0).getAsInt();
            if (countRule.get(1).getAsInt() > 0 && ThreadLocalRandom.current().nextInt(100) < Rules.DATA.get("luckyPercent").getAsInt()) count++;
            for (int i = 0; i < count; i++) {
                var item = new GameItem(pool.get(ThreadLocalRandom.current().nextInt(pool.size())));
                if (item.getMainAffix() <= 0) throw new IllegalStateException("Incomplete immersion affix resources");
                var plan = new RogueProgress.ImmersionRelic(); plan.objectId = new ObjectId().toHexString();
                plan.itemId = item.getItemId(); plan.mainAffix = item.getMainAffix();
                // Two-star relics legitimately roll zero initial substats in the retained generator.
                if (item.getSubAffixes() != null) plan.subAffixes.addAll(item.getSubAffixes());
                result.add(plan);
            }
        }
        if (result.isEmpty()) throw new IllegalStateException("Empty immersion plan");
        return result;
    }
}
