package emu.lunarcore.data;

import java.io.IOException;
import java.lang.reflect.Type;
import java.util.HashSet;
import java.util.Set;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;

public class ResourceDeserializers {

    protected static class LunarCoreIntDeserializer extends TypeAdapter<Integer> {
        @Override
        public Integer read(JsonReader reader) throws IOException {
            JsonToken token = reader.peek();
            if (token == JsonToken.NULL) {
                reader.nextNull();
                return 0;
            }
            String s = reader.nextString();
            try {
                return Integer.parseInt(s);
            } catch (NumberFormatException e) {
                try {
                    return (int) Long.parseLong(s);
                } catch (NumberFormatException e2) {
                    return (int) Double.parseDouble(s);
                }
            }
        }

        @Override
        public void write(JsonWriter writer, Integer value) throws IOException {
            writer.value(value);
        }
    }

    protected static class LunarCoreDoubleDeserializer implements JsonDeserializer<Double> {
        @Override
        public Double deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) throws JsonParseException {
            if (json.isJsonPrimitive()) {
                return json.getAsDouble();
            } else {
                // FixPoint
                var obj = json.getAsJsonObject();
                return obj.get("Value").getAsDouble();
            }
        }
    }

    protected static class LunarCoreHashDeserializer extends TypeAdapter<Long> {
        @Override
        public Long read(JsonReader reader) throws IOException {
            if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                return parseIntegerBits(readIntegerToken(reader), false);
            }

            String hash64 = null;
            String hash = null;
            String lowerHash = null;
            Set<String> present = new HashSet<>();
            reader.beginObject();
            while (reader.hasNext()) {
                String name = reader.nextName();
                if (name.equals("Hash64") || name.equals("Hash") || name.equals("hash")) {
                    if (!present.add(name)) {
                        throw new JsonParseException("Duplicate TextID hash field: " + name);
                    }
                    String value = readIntegerToken(reader);
                    switch (name) {
                        case "Hash64" -> hash64 = value;
                        case "Hash" -> hash = value;
                        case "hash" -> lowerHash = value;
                    }
                } else {
                    reader.skipValue();
                }
            }
            reader.endObject();

            // Native TextID carries a legacy 32-bit Hash alongside uint64 Hash64.
            // A malformed Hash64 must fail rather than fall back to that Hash.
            if (present.contains("Hash64")) {
                return parseIntegerBits(hash64, true);
            }
            if (present.contains("hash")) {
                long value = parseIntegerBits(lowerHash, false);
                if (present.contains("Hash") && value != parseIntegerBits(hash, false)) {
                    throw new JsonParseException("Conflicting legacy TextID hash fields");
                }
                return value;
            }
            if (present.contains("Hash")) {
                return parseIntegerBits(hash, false);
            }
            throw new JsonParseException("TextID object has no Hash64, Hash or hash field");
        }

        @Override
        public void write(JsonWriter writer, Long value) throws IOException {
            writer.value(value);
        }

        private static String readIntegerToken(JsonReader reader) throws IOException {
            JsonToken token = reader.peek();
            if (token == JsonToken.NUMBER || token == JsonToken.STRING) {
                return reader.nextString();
            }
            // Keep presence separate from validity so valid Hash64 takes priority
            // even when an unused legacy field has a different representation.
            reader.skipValue();
            return null;
        }

        private static long parseIntegerBits(String value, boolean unsignedOnly) {
            if (value == null || value.isEmpty()) {
                throw new JsonParseException("TextID hash must be a decimal integer");
            }
            boolean negative = value.charAt(0) == '-';
            int firstDigit = negative ? 1 : 0;
            if ((unsignedOnly && negative) || firstDigit == value.length()) {
                throw new JsonParseException("TextID Hash64 must be an unsigned decimal integer");
            }
            for (int index = firstDigit; index < value.length(); index++) {
                char digit = value.charAt(index);
                if (digit < '0' || digit > '9') {
                    throw new JsonParseException("TextID hash must be a decimal integer without a fraction or exponent");
                }
            }
            try {
                // Unsigned parsing preserves all 64 bits, including values above
                // Long.MAX_VALUE; signed legacy values retain their bit pattern.
                return negative ? Long.parseLong(value) : Long.parseUnsignedLong(value);
            } catch (NumberFormatException error) {
                throw new JsonParseException("TextID hash is outside the signed64/unsigned64 integer range");
            }
        }
    }
}
