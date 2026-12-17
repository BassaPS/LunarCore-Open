package emu.lunarcore.util;

import java.io.*;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.Strictness;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import emu.lunarcore.LunarCore;

public class JsonUtils {
    private static final Gson gson = new GsonBuilder().setDateFormat("dd-MM-yyyy hh:mm:ss").setPrettyPrinting().create();
    private static final Gson gsonCompact = new GsonBuilder().create();

    public static Gson getGsonFactory() {
        return gson;
    }

    /**
     * Encode an object to a JSON string
     */
    public static String encode(Object object) {
        return gson.toJson(object);
    }

    /**
     * Encode an object to a JSON string
     * @param object
     * @param compact
     * @return
     */
    public static String encode(Object object, boolean compact) {
        return compact ? gsonCompact.toJson(object) : gson.toJson(object);
    }

    public static JsonElement encodeToElement(Object object) {
        return gson.toJsonTree(object);
    }

    /**
     * Safely JSON decodes a given string.
     * @param jsonData The JSON-encoded data.
     * @return JSON decoded data, or null if an exception occurred.
     */
    public static <T> T decode(String jsonData, Class<T> classType) {
        try {
            return gson.fromJson(jsonData, classType);
        } catch (Exception ignored) {
            return null;
        }
    }

    public static <T> List<T> decodeList(String jsonData, Class<T> classType) {
        if (jsonData == null) return null;
        try {
            return gson.fromJson(jsonData, TypeToken.getParameterized(List.class, classType).getType());
        } catch (Exception ignored) {
            return null;
        }
    }

    public static <T> Set<T> decodeSet(String jsonData, Class<T> classType) {
        if (jsonData == null) return null;
        try {
            return gson.fromJson(jsonData, TypeToken.getParameterized(Set.class, classType).getType());
        } catch (Exception ignored) {
            return null;
        }
    }

    public static <T> T loadToClass(InputStreamReader fileReader, Class<T> classType) throws IOException {
        return gson.fromJson(fileReader, classType);
    }

    public static <T> T loadToClass(File file, Class<T> classType) throws IOException {
        try (InputStreamReader fileReader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
            return loadToClass(fileReader, classType);
        }
    }

    public static <T> List<T> loadToList(InputStreamReader fileReader, Class<T> classType) throws IOException {
        return gson.fromJson(fileReader, TypeToken.getParameterized(List.class, classType).getType());
    }

    public static <T> List<T> loadToList(String filename, Class<T> classType) throws IOException {
        try (InputStreamReader fileReader = new InputStreamReader(new FileInputStream(Utils.toFilePath(filename)), StandardCharsets.UTF_8)) {
            return loadToList(fileReader, classType);
        }
    }

    public static <T1, T2> Map<T1, T2> loadToMap(InputStreamReader fileReader, Class<T1> keyType, Class<T2> valueType) throws IOException {
        return gson.fromJson(fileReader, TypeToken.getParameterized(Map.class, keyType, valueType).getType());
    }

    public static <T1, T2> Map<T1, T2> loadToMap(String filename, Class<T1> keyType, Class<T2> valueType) throws IOException {
        try (InputStreamReader fileReader = new InputStreamReader(new FileInputStream(Utils.toFilePath(filename)), StandardCharsets.UTF_8)) {
            return loadToMap(fileReader, keyType, valueType);
        } catch (FileNotFoundException ignored) {
            LunarCore.getLogger().error("File not found: {}.", filename);
            return null;
        }
    }

    /**
     * Read either a legacy uint64-keyed TextMap dictionary or the native array
     * of {ID:{Hash64:...},Text:...} entries. Keys are canonical unsigned decimal
     * strings; identical entries coalesce and conflicting duplicates fail.
     * Streaming avoids a second full JSON tree for the large native TextMap.
     */
    public static Map<String, String> loadTextMap(String filename) throws IOException {
        try (InputStreamReader input = new InputStreamReader(
                new FileInputStream(Utils.toFilePath(filename)), StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT));
                JsonReader reader = new JsonReader(input)) {
            reader.setStrictness(Strictness.STRICT);
            Map<String, String> result = new LinkedHashMap<>();
            if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                reader.beginObject();
                while (reader.hasNext()) {
                    String id = unsignedTextId(reader.nextName());
                    putTextMapEntry(result, id, readTextMapText(reader));
                }
                reader.endObject();
            } else if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                reader.beginArray();
                while (reader.hasNext()) {
                    readNativeTextMapEntry(reader, result);
                }
                reader.endArray();
            } else {
                throw new IOException("TextMap root must be an object or array");
            }
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new IOException("TextMap contains trailing data");
            }
            return result;
        }
    }

    private static void readNativeTextMapEntry(JsonReader reader, Map<String, String> result) throws IOException {
        if (reader.peek() != JsonToken.BEGIN_OBJECT) {
            throw new IOException("Native TextMap entry must be an object");
        }
        String id = null;
        String text = null;
        Set<String> fields = new HashSet<>();
        reader.beginObject();
        while (reader.hasNext()) {
            String name = reader.nextName();
            if (!fields.add(name)) {
                throw new IOException("Duplicate native TextMap entry field: " + name);
            }
            switch (name) {
                case "ID" -> id = readNativeTextMapId(reader);
                case "Text" -> text = readTextMapText(reader);
                default -> reader.skipValue(); // HasParam and other metadata do not alter the text.
            }
        }
        reader.endObject();
        if (id == null || text == null) {
            throw new IOException("Native TextMap entry requires ID.Hash64 and Text");
        }
        putTextMapEntry(result, id, text);
    }

    private static String readNativeTextMapId(JsonReader reader) throws IOException {
        if (reader.peek() != JsonToken.BEGIN_OBJECT) {
            throw new IOException("Native TextMap ID must be an object containing Hash64");
        }
        String id = null;
        Set<String> fields = new HashSet<>();
        reader.beginObject();
        while (reader.hasNext()) {
            String name = reader.nextName();
            if (!fields.add(name)) {
                throw new IOException("Duplicate native TextMap ID field: " + name);
            }
            if (name.equals("Hash64")) {
                JsonToken token = reader.peek();
                if (token != JsonToken.NUMBER && token != JsonToken.STRING) {
                    throw new IOException("Native TextMap Hash64 must be an unsigned decimal integer");
                }
                id = unsignedTextId(reader.nextString());
            } else {
                reader.skipValue(); // Hash is the legacy 32-bit identifier, not this TextMap key.
            }
        }
        reader.endObject();
        if (id == null) {
            throw new IOException("Native TextMap ID is missing Hash64");
        }
        return id;
    }

    private static String readTextMapText(JsonReader reader) throws IOException {
        if (reader.peek() != JsonToken.STRING) {
            throw new IOException("TextMap text must be a string");
        }
        return reader.nextString();
    }

    private static String unsignedTextId(String value) throws IOException {
        if (value.isEmpty()) {
            throw new IOException("TextMap ID must be an unsigned decimal integer");
        }
        for (int index = 0; index < value.length(); index++) {
            char digit = value.charAt(index);
            if (digit < '0' || digit > '9') {
                throw new IOException("TextMap ID must be an unsigned decimal integer without a fraction or exponent");
            }
        }
        try {
            return Long.toUnsignedString(Long.parseUnsignedLong(value));
        } catch (NumberFormatException error) {
            throw new IOException("TextMap ID exceeds uint64");
        }
    }

    private static void putTextMapEntry(Map<String, String> result, String id, String text) throws IOException {
        String previous = result.putIfAbsent(id, text);
        if (previous != null && !previous.equals(text)) {
            throw new IOException("Conflicting duplicate TextMap ID: " + id);
        }
    }
}
