package emu.lunarcore.server.packet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import emu.lunarcore.LunarCore;
import us.hebi.quickbuf.ProtoSink;

/** Current cycle calendar only. This boundary never awards score or writes claim/progress state. */
public final class NativeCycleScore4752 {
    public record Period(long begin, long end) {}
    public record Rules(long anchor, long periodSeconds) {
        public Period at(long now) {
            if (periodSeconds <= 0) throw new IllegalArgumentException("invalid_period");
            long cycle = now < anchor ? 0 : Math.floorDiv(Math.subtractExact(now, anchor), periodSeconds);
            long begin = Math.addExact(anchor, Math.multiplyExact(cycle, periodSeconds));
            return new Period(begin, Math.subtractExact(Math.addExact(begin, periodSeconds), 1));
        }
    }
    private NativeCycleScore4752() {}
    private static final class Configuration {
        private static final Rules RULES = load();
        private static Rules load() {
            try { return readRules(Path.of(LunarCore.getConfig().getResourceDir(), "ExcelOutput", "ConstValueCommon.json")); }
            catch (IOException | RuntimeException unavailable) {
                LunarCore.getLogger().warn("CycleScore calendar unavailable in ConstValueCommon.json: {}", unavailable.getClass().getSimpleName());
                return null;
            }
        }
    }
    public static Rules readRules(Path file) throws IOException {
        JsonElement data;
        try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) { data = JsonParser.parseReader(reader); }
        if (!data.isJsonArray()) throw new IllegalArgumentException("invalid_constants_shape");
        JsonObject date = null, refresh = null;
        for (var value : data.getAsJsonArray()) {
            var row = value.getAsJsonObject();
            if (!row.has("ConstValueName")) continue;
            String name = row.get("ConstValueName").getAsString();
            if (name.equals("CycleScore_StartDate")) { if (date != null) throw new IllegalArgumentException("duplicate_cycle_date"); date = row; }
            if (name.equals("CycleScore_Refresh")) { if (refresh != null) throw new IllegalArgumentException("duplicate_cycle_refresh"); refresh = row; }
        }
        if (date == null || refresh == null) throw new IllegalArgumentException("missing_cycle_constants");
        var encodedDate = typedValue(date, "STRING");
        JsonElement decodedDate = JsonParser.parseString(encodedDate);
        if (!decodedDate.isJsonPrimitive() || !decodedDate.getAsJsonPrimitive().isString()) throw new IllegalArgumentException("invalid_cycle_date");
        long days = Long.parseLong(typedValue(refresh, "INT"));
        if (days <= 0) throw new IllegalArgumentException("invalid_cycle_refresh");
        var formatter = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT);
        // Existing server/reference calendar convention. The date and refresh interval are current resource values.
        long anchor = LocalDateTime.parse(decodedDate.getAsString(), formatter).toEpochSecond(ZoneOffset.ofHours(8));
        return new Rules(anchor, Math.multiplyExact(days, 86400L));
    }
    private static String typedValue(JsonObject row, String expectedType) {
        if (!row.has("Value") || !row.get("Value").isJsonObject()) throw new IllegalArgumentException("invalid_typed_cycle_constant");
        var value = row.getAsJsonObject("Value");
        if (!value.has("Type") || !expectedType.equals(value.get("Type").getAsString()) || !value.has("Value")
                || !value.get("Value").isJsonPrimitive() || !value.get("Value").getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("invalid_typed_cycle_constant");
        return value.get("Value").getAsString();
    }
    public static byte[] current() {
        var rules = Configuration.RULES;
        // 4.8.51 CycleScoreRewardGetDataScRsp (4122): calendar=5, retcode=9 (tag = (9<<3)=72)
        return rules == null ? new byte[] {72, 1} : response(rules.at(System.currentTimeMillis() / 1000));
    }
    public static byte[] response(Period period) {
        // 4.8.51 CycleScoreRewardGetDataScRsp (4122): 5=GAAMBBFPCHB(1=end_time, 6=start_time), 9=retcode
        var body = new ByteArrayOutputStream();
        try {
            var calendar = new ByteArrayOutputStream(); var child = ProtoSink.newInstance(calendar);
            child.writeInt64(1, period.end()); child.writeInt64(6, period.begin());
            var output = ProtoSink.newInstance(body); output.writeUInt32NoTag((5 << 3) | 2);
            output.writeUInt32NoTag(calendar.size()); output.writeRawBytes(calendar.toByteArray());
            return body.toByteArray();
        } catch (IOException impossible) { throw new IllegalStateException("Could not encode current CycleScore calendar", impossible); }
    }
}
