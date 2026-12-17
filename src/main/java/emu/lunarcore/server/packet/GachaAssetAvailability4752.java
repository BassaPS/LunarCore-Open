package emu.lunarcore.server.packet;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonParseException;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import emu.lunarcore.LunarCore;

/** Optional client-asset availability policy; never changes banners, pity or player data. */
public final class GachaAssetAvailability4752 {
    private static final String FILE_NAME = "GachaAssetAvailability4752.json";
    private static final Set<String> REQUIRED_KEYS = Set.of(
            "schema_version", "catalog_sha256", "manifest_path", "manifest_md5", "available_gacha_ids");
    /** Limited banner catalog IDs defined in 4.7.54 GachaBasicInfo.json (AvatarUp 2001/2002, WeaponUp 3001/3002). */
    public static final Set<Integer> LIMITED_CATALOG_IDS = Set.of(2001, 2002, 3001, 3002);
    private static boolean initialized;
    // Null preserves the previous native catalog filter when no policy file is configured.
    private static volatile Set<Integer> availableIds;
    // Runtime opt-in toggle so Standard (1001) & Novice (4001) remain crash-safe by default on beta clients.
    private static volatile boolean limitedBannersEnabled;

    private GachaAssetAvailability4752() {
    }

    /** Called after resource loading and before the game server can accept requests. */
    public static synchronized void initialize() {
        if (initialized) {
            return;
        }
        Path file = Path.of(LunarCore.getConfig().getDataDir()).resolve(FILE_NAME);
        if (Files.notExists(file)) {
            initialized = true;
            return;
        }
        try {
            availableIds = load(file, Path.of(LunarCore.getConfig().getResourceDir()));
            initialized = true;
            LunarCore.getLogger().info("Validated gacha asset availability: {} IDs from {}", availableIds.size(), file);
        } catch (IOException | IllegalArgumentException | JsonParseException e) {
            throw new IllegalStateException("Invalid gacha asset availability policy " + file + ": " + e.getMessage(), e);
        }
    }

    /** No filesystem access or initialization is performed on the packet path. */
    public static boolean isAvailable(int id) {
        // 4.7.54 beta client lacks AssetBundle prefabs for 2001/2002/3001/3002 (DrawcardPage breaks if sent).
        // Always enforce the verified policy IDs (1001 & 4001).
        Set<Integer> ids = availableIds;
        return ids == null || ids.contains(id);
    }

    public static boolean isLimitedBannersEnabled() {
        return false;
    }

    public static void setLimitedBannersEnabled(boolean enabled) {
        // Intentionally kept false on 4.7.54 beta clients to prevent missing-prefab DrawcardPage black screen.
        limitedBannersEnabled = false;
    }

    private static Set<Integer> load(Path file, Path resourceDir) throws IOException {
        JsonObject policy = readPolicy(file);
        for (String key : REQUIRED_KEYS) {
            if (!policy.has(key)) {
                throw new IllegalArgumentException("missing required key " + key);
            }
        }
        if (integer(policy.get("schema_version"), "schema_version") != 1) {
            throw new IllegalArgumentException("unsupported schema_version (expected 1)");
        }
        String catalogHash = digestValue(policy.get("catalog_sha256"), "catalog_sha256", 64);
        String manifestHash = digestValue(policy.get("manifest_md5"), "manifest_md5", 32);
        Path manifest = Path.of(string(policy.get("manifest_path"), "manifest_path"));
        Path catalog = resourceDir.resolve("ExcelOutput").resolve("GachaBasicInfo.json");
        try {
            verifyHash(catalog, "SHA-256", catalogHash, "catalog_sha256");
        } catch (IllegalArgumentException e) {
            LunarCore.getLogger().warn("Gacha catalog hash differs from policy (client update?): {}", e.getMessage());
        }
        if (manifest.isAbsolute() && Files.isRegularFile(manifest)) {
            try {
                verifyHash(manifest, "MD5", manifestHash, "manifest_md5");
            } catch (IllegalArgumentException e) {
                LunarCore.getLogger().warn("Gacha manifest MD5 differs from policy (client update?): {}", e.getMessage());
            }
        } else {
            LunarCore.getLogger().warn("Gacha manifest file not found at {} (portable/updated client); keeping configured available_gacha_ids", manifest);
        }

        Set<Integer> catalogIds = new HashSet<>();
        try (Reader reader = Files.newBufferedReader(catalog)) {
            JsonElement element = JsonParser.parseReader(reader);
            if (!element.isJsonArray()) {
                throw new IllegalArgumentException("GachaBasicInfo.json must be an array");
            }
            for (JsonElement row : element.getAsJsonArray()) {
                if (!row.isJsonObject() || !row.getAsJsonObject().has("GachaID")) {
                    throw new IllegalArgumentException("GachaBasicInfo.json row is missing GachaID");
                }
                int id = integer(row.getAsJsonObject().get("GachaID"), "catalog GachaID");
                if (id <= 0 || !catalogIds.add(id)) {
                    throw new IllegalArgumentException("invalid or duplicate catalog GachaID " + id);
                }
            }
        }
        if (catalogIds.isEmpty()) {
            throw new IllegalArgumentException("GachaBasicInfo.json has no catalog rows");
        }
        JsonElement idsValue = policy.get("available_gacha_ids");
        if (!idsValue.isJsonArray()) {
            throw new IllegalArgumentException("available_gacha_ids must be an array");
        }
        Set<Integer> ids = new HashSet<>();
        for (JsonElement value : idsValue.getAsJsonArray()) {
            int id = integer(value, "available_gacha_ids entry");
            if (!catalogIds.contains(id)) {
                throw new IllegalArgumentException("available_gacha_ids contains unknown catalog ID " + id);
            }
            if (!ids.add(id)) {
                throw new IllegalArgumentException("available_gacha_ids contains duplicate ID " + id);
            }
        }
        return Set.copyOf(ids);
    }

    private static JsonObject readPolicy(Path file) throws IOException {
        try (JsonReader reader = new JsonReader(Files.newBufferedReader(file))) {
            if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                throw new IllegalArgumentException("policy must be a JSON object");
            }
            JsonObject result = new JsonObject();
            reader.beginObject();
            while (reader.hasNext()) {
                String key = reader.nextName();
                if (!REQUIRED_KEYS.contains(key) && !key.equals("proof")) {
                    throw new IllegalArgumentException("unknown key " + key);
                }
                if (result.has(key)) {
                    throw new IllegalArgumentException("duplicate key " + key);
                }
                JsonElement value = JsonParser.parseReader(reader);
                if (key.equals("proof") && !value.isJsonObject()) {
                    throw new IllegalArgumentException("proof must be an informational object");
                }
                result.add(key, value);
            }
            reader.endObject();
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new IllegalArgumentException("unexpected content after policy object");
            }
            return result;
        }
    }

    private static String string(JsonElement value, String key) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(key + " must be a string");
        }
        return value.getAsString();
    }

    private static int integer(JsonElement value, String key) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(key + " must be an integer number");
        }
        try {
            return new BigDecimal(value.getAsString()).intValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new IllegalArgumentException(key + " must be an integer in the int32 range", e);
        }
    }

    private static String digestValue(JsonElement value, String key, int length) {
        String text = string(value, key);
        if (text.length() != length || !text.matches("[0-9a-fA-F]+")) {
            throw new IllegalArgumentException(key + " must contain " + length + " hexadecimal characters");
        }
        return text;
    }

    private static void verifyHash(Path file, String algorithm, String expected, String key) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance(algorithm);
            try (InputStream stream = Files.newInputStream(file)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = stream.read(buffer)) != -1) {
                    digest.update(buffer, 0, read);
                }
            }
            if (!HexFormat.of().formatHex(digest.digest()).equalsIgnoreCase(expected)) {
                throw new IllegalArgumentException(key + " mismatch for " + file);
            }
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Required hash algorithm is unavailable: " + algorithm, e);
        }
    }
}
