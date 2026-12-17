package emu.lunarcore.command;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import emu.lunarcore.LunarCore;

/**
 * Lazy-loaded Japanese TextMap + ExcelOutput catalog for /id (Japanese keyword & ID lookup)
 * and localized item/avatar/lightcone/cosmetic display names in chat command replies.
 */
public final class JpTextMapCatalog {
    public record Entry(int id, String category, String nameJp) {}

    private static final Pattern RUBY_START = Pattern.compile("\\{RUBY_B#[^}]*\\}");
    private static final Pattern RUBY_END = Pattern.compile("\\{RUBY_E#\\}");
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]+>");

    private static volatile Snapshot cache;

    private record Snapshot(
            Map<Integer, String> itemNames,
            Map<Integer, String> avatarNames,
            Map<Integer, String> equipmentNames,
            Map<Integer, String> relicNames,
            List<Entry> allEntries
    ) {}

    private JpTextMapCatalog() {}

    public static String getItemName(int id) {
        var s = get();
        String n = s.itemNames.get(id);
        if (n != null && !n.isEmpty()) return n;
        n = s.avatarNames.get(id);
        if (n != null && !n.isEmpty()) return n;
        n = s.equipmentNames.get(id);
        if (n != null && !n.isEmpty()) return n;
        n = s.relicNames.get(id);
        return (n != null && !n.isEmpty()) ? n : ("ID:" + id);
    }

    public static String getAvatarName(int id) {
        String n = get().avatarNames.get(id);
        return (n != null && !n.isEmpty()) ? n : ("キャラ:" + id);
    }

    public static List<Entry> search(String query, String categoryFilter, int limit) {
        if (query == null || query.isBlank()) return List.of();
        String q = query.trim().toLowerCase(Locale.ROOT);
        String cat = categoryFilter == null ? "" : categoryFilter.trim().toLowerCase(Locale.ROOT);
        int exactId = -1;
        try { exactId = Integer.parseInt(q); } catch (NumberFormatException ignored) {}

        List<Entry> exact = new ArrayList<>();
        List<Entry> partial = new ArrayList<>();
        for (Entry e : get().allEntries) {
            if (!cat.isEmpty() && !matchesCategory(e.category(), cat)) continue;
            if (exactId > 0 && e.id() == exactId) {
                exact.add(e);
            } else if (e.nameJp().toLowerCase(Locale.ROOT).contains(q) || String.valueOf(e.id()).contains(q)) {
                partial.add(e);
            }
        }
        List<Entry> out = new ArrayList<>(Math.min(limit, exact.size() + partial.size()));
        for (Entry e : exact) {
            if (out.size() >= limit) break;
            out.add(e);
        }
        for (Entry e : partial) {
            if (out.size() >= limit) break;
            out.add(e);
        }
        return out;
    }

    private static boolean matchesCategory(String entryCat, String filter) {
        return switch (filter) {
            case "a", "avatar", "char", "キャラ" -> entryCat.equals("キャラ");
            case "lc", "lightcone", "equip", "光円錐" -> entryCat.equals("光円錐");
            case "r", "relic", "遺物" -> entryCat.equals("遺物");
            case "theme", "phone", "壁紙", "スマホ" -> entryCat.equals("スマホ壁紙");
            case "card", "カード" -> entryCat.equals("カード");
            case "icon", "アイコン" -> entryCat.equals("アイコン");
            case "bubble", "吹き出し" -> entryCat.equals("チャット枠");
            case "item", "i", "mat", "素材", "アイテム" -> entryCat.equals("アイテム");
            default -> entryCat.toLowerCase(Locale.ROOT).contains(filter);
        };
    }

    private static Snapshot get() {
        var c = cache;
        if (c != null) return c;
        synchronized (JpTextMapCatalog.class) {
            if (cache == null) cache = load();
            return cache;
        }
    }

    private static Path resolveBaseDir() {
        List<Path> candidates = new ArrayList<>();
        if (LunarCore.getConfig() != null && LunarCore.getConfig().getResourceDir() != null) {
            candidates.add(Path.of(LunarCore.getConfig().getResourceDir()));
        }
        candidates.add(Path.of("E:\\privateserver\\HSR-server\\lunercore-project\\turnbasedgamedata"));
        candidates.add(Path.of("resources"));
        for (Path p : candidates) {
            if (Files.isRegularFile(p.resolve("TextMap").resolve("TextMapJP.json"))) {
                return p;
            }
        }
        return candidates.get(0);
    }

    private static String clean(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String s = RUBY_START.matcher(raw).replaceAll("");
        s = RUBY_END.matcher(s).replaceAll("");
        s = HTML_TAG.matcher(s).replaceAll("");
        return s.replace("\\n", " ").trim();
    }

    private static String resolveHash(Map<String, String> tm, JsonObject obj, String field) {
        if (obj == null || !obj.has(field)) return "";
        JsonElement el = obj.get(field);
        if (el.isJsonObject()) {
            JsonObject hObj = el.getAsJsonObject();
            if (hObj.has("Hash64")) {
                String v = tm.get(hObj.get("Hash64").getAsString());
                if (v != null && !v.isEmpty()) return clean(v);
            }
            if (hObj.has("Hash")) {
                String v = tm.get(hObj.get("Hash").getAsString());
                if (v != null && !v.isEmpty()) return clean(v);
            }
            return "";
        }
        if (el.isJsonPrimitive()) {
            String v = el.getAsString();
            return clean(tm.getOrDefault(v, v));
        }
        return "";
    }

    private static List<JsonObject> readRows(Path file) {
        List<JsonObject> out = new ArrayList<>();
        if (!Files.isRegularFile(file)) return out;
        try (var reader = Files.newBufferedReader(file, java.nio.charset.StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            if (root.isJsonArray()) {
                for (JsonElement el : root.getAsJsonArray()) if (el.isJsonObject()) out.add(el.getAsJsonObject());
            } else if (root.isJsonObject()) {
                for (var e : root.getAsJsonObject().entrySet()) if (e.getValue().isJsonObject()) out.add(e.getValue().getAsJsonObject());
            }
        } catch (Exception ignored) {}
        return out;
    }

    private static void loadTextMap(Path tmPath, Map<String, String> tm) {
        if (!Files.isRegularFile(tmPath)) return;
        try (var br = Files.newBufferedReader(tmPath, java.nio.charset.StandardCharsets.UTF_8);
             var jr = new com.google.gson.stream.JsonReader(br)) {
            var tok = jr.peek();
            if (tok == com.google.gson.stream.JsonToken.BEGIN_OBJECT) {
                jr.beginObject();
                while (jr.hasNext()) {
                    String k = jr.nextName();
                    if (jr.peek() == com.google.gson.stream.JsonToken.STRING) {
                        tm.put(k, jr.nextString());
                    } else {
                        jr.skipValue();
                    }
                }
                jr.endObject();
            } else if (tok == com.google.gson.stream.JsonToken.BEGIN_ARRAY) {
                jr.beginArray();
                while (jr.hasNext()) {
                    jr.beginObject();
                    String text = null;
                    String hash = null;
                    String hash64 = null;
                    while (jr.hasNext()) {
                        String name = jr.nextName();
                        if ("Text".equals(name) && jr.peek() == com.google.gson.stream.JsonToken.STRING) {
                            text = jr.nextString();
                        } else if ("ID".equals(name) && jr.peek() == com.google.gson.stream.JsonToken.BEGIN_OBJECT) {
                            jr.beginObject();
                            while (jr.hasNext()) {
                                String idField = jr.nextName();
                                if ("Hash64".equals(idField)) hash64 = jr.nextString();
                                else if ("Hash".equals(idField)) hash = jr.nextString();
                                else jr.skipValue();
                            }
                            jr.endObject();
                        } else {
                            jr.skipValue();
                        }
                    }
                    jr.endObject();
                    if (text != null && !text.isEmpty()) {
                        if (hash64 != null) tm.put(hash64, text);
                        if (hash != null) tm.putIfAbsent(hash, text);
                    }
                }
                jr.endArray();
            }
        } catch (Exception ignored) {}
    }

    private static Snapshot load() {
        Path base = resolveBaseDir();
        Path tmPath = base.resolve("TextMap").resolve("TextMapJP.json");
        Map<String, String> tm = new HashMap<>(524288);
        loadTextMap(tmPath, tm);

        Path excel = base.resolve("ExcelOutput");
        if (!Files.isDirectory(excel) && LunarCore.getConfig() != null && LunarCore.getConfig().getResourceDir() != null) {
            excel = Path.of(LunarCore.getConfig().getResourceDir(), "ExcelOutput");
        }

        Map<Integer, String> itemNames = new LinkedHashMap<>();
        Map<Integer, String> avatarNames = new LinkedHashMap<>();
        Map<Integer, String> equipNames = new LinkedHashMap<>();
        Map<Integer, String> relicNames = new LinkedHashMap<>();
        List<Entry> entries = new ArrayList<>(8192);
        Set<String> dedup = new HashSet<>();

        // 1. Avatars
        for (JsonObject o : readRows(excel.resolve("AvatarConfig.json"))) {
            if (!o.has("AvatarID")) continue;
            int id = o.get("AvatarID").getAsInt();
            String name = resolveHash(tm, o, "AvatarName");
            if (name.isEmpty() || name.equals("{NICKNAME}")) name = "開拓者(" + id + ")";
            avatarNames.put(id, name);
            if (dedup.add("A:" + id)) entries.add(new Entry(id, "キャラ", name));
        }

        // 2. Light Cones (EquipmentConfig)
        for (JsonObject o : readRows(excel.resolve("EquipmentConfig.json"))) {
            if (!o.has("EquipmentID")) continue;
            int id = o.get("EquipmentID").getAsInt();
            String name = resolveHash(tm, o, "EquipmentName");
            if (!name.isEmpty()) {
                equipNames.put(id, name);
                itemNames.putIfAbsent(id, name);
                if (dedup.add("E:" + id)) entries.add(new Entry(id, "光円錐", name));
            }
        }

        // 3. Items (including PhoneTheme, PersonalCard, ChatBubble, HeadIcon, Materials)
        for (String fn : List.of("ItemConfig.json", "ItemConfigAvatarPlayerIcon.json", "ItemConfigRelic.json")) {
            for (JsonObject o : readRows(excel.resolve(fn))) {
                if (!o.has("ID")) continue;
                int id = o.get("ID").getAsInt();
                String name = resolveHash(tm, o, "ItemName");
                if (name.isEmpty()) continue;
                String sub = o.has("ItemSubType") && o.get("ItemSubType").isJsonPrimitive() ? o.get("ItemSubType").getAsString() : "";
                String main = o.has("ItemMainType") && o.get("ItemMainType").isJsonPrimitive() ? o.get("ItemMainType").getAsString() : "";
                itemNames.putIfAbsent(id, name);
                String cat = switch (sub) {
                    case "PhoneTheme" -> "スマホ壁紙";
                    case "PersonalCard" -> "カード";
                    case "ChatBubble" -> "チャット枠";
                    case "HeadIcon" -> "アイコン";
                    default -> main.equals("Relic") ? "遺物" : main.equals("Equipment") ? "光円錐" : "アイテム";
                };
                if (cat.equals("遺物")) relicNames.putIfAbsent(id, name);
                if (cat.equals("光円錐") && equipNames.containsKey(id)) continue;
                if (dedup.add(cat + ":" + id)) entries.add(new Entry(id, cat, name));
            }
        }

        return new Snapshot(
                Collections.unmodifiableMap(itemNames),
                Collections.unmodifiableMap(avatarNames),
                Collections.unmodifiableMap(equipNames),
                Collections.unmodifiableMap(relicNames),
                Collections.unmodifiableList(entries));
    }
}
