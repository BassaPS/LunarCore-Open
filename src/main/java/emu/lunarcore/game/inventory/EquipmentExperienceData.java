package emu.lunarcore.game.inventory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.OptionalInt;
import com.google.gson.JsonParser;
import emu.lunarcore.LunarCore;
import emu.lunarcore.data.GameData;

/** Primary equipment recycling XP; the resource dependency is cached and never guessed. */
public final class EquipmentExperienceData {
    private EquipmentExperienceData() { }

    private static final class Recycling {
        private static final OptionalInt RATIO = loadRecyclingRatio();
    }

    public static OptionalInt providedExperience(GameItem item) {
        if (item == null || item.getExcel() == null) return OptionalInt.empty();
        int base = item.getExcel().getEquipmentExp();
        if (base <= 0) return OptionalInt.empty();
        if (!item.getExcel().isEquipment()) return OptionalInt.of(base);
        if (item.getLevel() < 1 || item.getLevel() > 80 || item.getExp() < 0) return OptionalInt.empty();
        try {
            long invested = item.getExp();
            for (int level = 1; level < item.getLevel(); level++) {
                int required = GameData.getEquipmentExpRequired(item.getExcel().getEquipmentExcel().getExpType(), level);
                if (required <= 0) return OptionalInt.empty();
                invested = Math.addExact(invested, required);
            }
            if (invested == 0) return OptionalInt.of(base);
            var ratio = Recycling.RATIO;
            if (ratio.isEmpty()) return OptionalInt.empty();
            // Native EquipmentItemData.GetProvideExp floors the recycled part per unique item.
            long recycled = Math.multiplyExact(invested, ratio.getAsInt()) / 100;
            return OptionalInt.of(Math.toIntExact(Math.addExact(base, recycled)));
        } catch (ArithmeticException invalidExperience) {
            return OptionalInt.empty();
        }
    }

    private static OptionalInt loadRecyclingRatio() {
        OptionalInt ratio;
        try {
            ratio = readRecyclingRatio(Path.of(LunarCore.getConfig().getResourceDir(),
                    "ExcelOutput", "ConstValueCommon.json"));
        } catch (RuntimeException invalidPath) {
            ratio = OptionalInt.empty();
        }
        if (ratio.isEmpty()) LunarCore.getLogger().warn(
                "Equipment experience: native recycling ratio unavailable; trained ingredients are unsupported");
        return ratio;
    }

    static OptionalInt readRecyclingRatio(Path file) {
        try {
            if (Files.size(file) > 2_000_000) return OptionalInt.empty();
            try (var input = Files.newBufferedReader(file)) {
                var rows = JsonParser.parseReader(input).getAsJsonArray();
                if (rows.size() > 10_000) return OptionalInt.empty();
                Integer ratio = null;
                for (var value : rows) {
                    var row = value.getAsJsonObject();
                    if (!row.has("ConstValueName") || !"Equipment_Exp_Recyle_Ratio".equals(
                            row.get("ConstValueName").getAsString())) continue;
                    if (ratio != null) return OptionalInt.empty();
                    var data = row.getAsJsonObject("Value");
                    if (data == null || !"INT".equals(data.get("Type").getAsString())) return OptionalInt.empty();
                    ratio = Integer.valueOf(data.get("Value").getAsString());
                    if (ratio < 0 || ratio > 100) return OptionalInt.empty();
                }
                return ratio == null ? OptionalInt.empty() : OptionalInt.of(ratio);
            }
        } catch (IOException | RuntimeException invalidResource) {
            return OptionalInt.empty();
        }
    }
}
