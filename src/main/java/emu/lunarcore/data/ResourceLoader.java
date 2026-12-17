package emu.lunarcore.data;

import java.io.*;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import emu.lunarcore.data.config.*;

import org.reflections.Reflections;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import emu.lunarcore.LunarCore;
import emu.lunarcore.data.ResourceDeserializers.LunarCoreDoubleDeserializer;
import emu.lunarcore.data.ResourceDeserializers.LunarCoreHashDeserializer;
import emu.lunarcore.data.ResourceDeserializers.LunarCoreIntDeserializer;
import emu.lunarcore.data.config.FloorInfo.FloorGroupSimpleInfo;
import emu.lunarcore.data.resource.ResourceBase;
import emu.lunarcore.data.resource.ResourceMap;
import emu.lunarcore.data.resource.ResourceType;
import emu.lunarcore.util.Utils;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import lombok.Getter;

public class ResourceLoader {
    private static boolean loaded = false;

    // Special gson factory we create for loading resources
    @Getter private static final Gson gson = new GsonBuilder()
            .registerTypeAdapter(int.class, new LunarCoreIntDeserializer())
            .registerTypeAdapter(Integer.class, new LunarCoreIntDeserializer())
            .registerTypeAdapter(double.class, new LunarCoreDoubleDeserializer())
            .registerTypeAdapter(long.class, new LunarCoreHashDeserializer())
            .create();

    // Load all resources
    public static void loadAll() {
        // Make sure we don't load more than once
        if (loaded) return;

        // Create data folder if it doesnt exist when starting the server
        checkDataFolder();
        // Start loading resources
        loadResources();
        // Load floor infos after resources
        loadFloorInfos();
        // Load maze abilities
        loadMazeAbilities();
        
        // Done
        loaded = true;
        LunarCore.getLogger().info("Resource loading complete");
    }
    
    private static void checkDataFolder() {
        File dir = new File(LunarCore.getConfig().getDataDir());
        if (!dir.exists()) {
            dir.mkdir();
        }
    }
    
    @SuppressWarnings("unchecked")
    private static <T> ResourceMap<T> getMapForExcel(Class<T> dataClass, Class<?> resourceDefinition) {
        ResourceMap<T> table = null;
        Field field = null;
        
        try {
            field = dataClass.getDeclaredField(Utils.lowerCaseFirstChar(resourceDefinition.getSimpleName()) + "Map");
            if (field == null) {
                field = dataClass.getDeclaredField(resourceDefinition.getSimpleName() + "Map");
            }
            
            field.setAccessible(true);
            table = (ResourceMap<T>) field.get(null);
            field.setAccessible(false);
        } catch (Exception e) {

        }

        return table;
    }

    private static List<Class<?>> getResourceDefClasses() {
        Reflections reflections = LunarCore.getStartupReflections();
        Set<?> classes = reflections.getSubTypesOf(ResourceBase.class);

        List<Class<?>> classList = new ArrayList<>(classes.size());
        classes.forEach(o -> {
            Class<?> c = (Class<?>) o;
            if (c.getAnnotation(ResourceType.class) != null) {
                classList.add(c);
            }
        });

        classList.sort((a, b) -> b.getAnnotation(ResourceType.class).loadPriority().value() - a.getAnnotation(ResourceType.class).loadPriority().value());

        return classList;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void loadResources() {
        for (Class<?> resourceDefinition : getResourceDefClasses()) {
            // Get annotation
            ResourceType type = resourceDefinition.getAnnotation(ResourceType.class);
            if (type == null) continue;

            // Get map for this excel
            ResourceMap map = ResourceLoader.getMapForExcel(type.gameDataClass(), resourceDefinition);

            try {
                int count = 0;
                // Some client exports repeat the complete aggregate table for
                // each alias. Register identical bytes once per resource type,
                // including onLoad callbacks; distinct shards remain additive.
                Map<String, String> firstAliasByHash = new HashMap<>();
                for (String name : type.name()) {
                    if (type.name().length > 1) {
                        File file = new File(LunarCore.getConfig().getResourceDir() + "/ExcelOutput/" + name);
                        String hash = resourceHash(file);
                        String first = firstAliasByHash.putIfAbsent(hash, name);
                        if (first != null) {
                            LunarCore.getLogger().info("Skipping identical resource alias {} (same bytes as {}).", name, first);
                            continue;
                        }
                    }
                    count += loadFromResource(resourceDefinition, type, name, map);
                }
                
                LunarCore.getLogger().info("Loaded " + count + " " + resourceDefinition.getSimpleName() + "s.");
            } catch (FileNotFoundException e) {
                LunarCore.getLogger().error("Resource file not found: {}.", Arrays.toString(type.name()));
            } catch (Exception e) {
                LunarCore.getLogger().error("Error loading resource file: " + Arrays.toString(type.name()), e);
            }
        }
    }

    private static String resourceHash(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (DigestInputStream input = new DigestInputStream(new FileInputStream(file), digest)) {
            input.transferTo(OutputStream.nullOutputStream());
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static boolean isNestedExcelObject(File file) throws IOException {
        try (JsonReader peek = new JsonReader(new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8), 8192))) {
            if (peek.peek() != JsonToken.BEGIN_OBJECT) return false;
            peek.beginObject();
            if (!peek.hasNext()) return false;
            peek.nextName();
            if (peek.peek() != JsonToken.BEGIN_OBJECT) return false;
            peek.beginObject();
            if (!peek.hasNext()) return false;
            String innerKey = peek.nextName();
            try {
                Integer.parseInt(innerKey);
                return true;
            } catch (NumberFormatException ignored) {
                return false;
            }
        }
    }

    private static <T> boolean registerExcel(T obj, ResourceMap<T> map) {
        if (obj == null) return false;
        try {
            ResourceBase excel = (ResourceBase) obj;
            excel.onLoad();
            if (map != null) {
                map.add(obj);
            }
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    private static <T> int loadFromResource(Class<T> c, ResourceType type, String fileName, ResourceMap<T> map) throws Exception {
        File file = new File(LunarCore.getConfig().getResourceDir() + "/ExcelOutput/" + fileName);
        if (!file.exists()) {
            throw new FileNotFoundException(file.getPath());
        }

        // Stream directly via JsonReader without building a full Gson DOM tree or temporary List/Map copy.
        int count = 0;
        try (JsonReader reader = new JsonReader(new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8), 65536))) {
            JsonToken first = reader.peek();
            if (first == JsonToken.BEGIN_ARRAY) {
                reader.beginArray();
                while (reader.hasNext()) {
                    T obj = gson.fromJson(reader, c);
                    if (registerExcel(obj, map)) count++;
                }
                reader.endArray();
            } else if (first == JsonToken.BEGIN_OBJECT) {
                boolean nested = isNestedExcelObject(file);
                reader.beginObject();
                while (reader.hasNext()) {
                    reader.nextName();
                    if (nested) {
                        if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                            reader.beginObject();
                            while (reader.hasNext()) {
                                reader.nextName();
                                T obj = gson.fromJson(reader, c);
                                if (registerExcel(obj, map)) count++;
                            }
                            reader.endObject();
                        } else {
                            reader.skipValue();
                        }
                    } else {
                        T obj = gson.fromJson(reader, c);
                        if (registerExcel(obj, map)) count++;
                    }
                }
                reader.endObject();
            } else {
                throw new Exception("Invalid excel file: " + fileName);
            }
        }
        return count;
    }

    /** Loads a single FloorInfo and its main-dimension groups on demand in declared group order. */
    public static FloorInfo loadSingleFloorInfo(String floorName) {
        if (floorName == null || floorName.isEmpty()) return null;
        String resDir = LunarCore.getConfig().getResourceDir();
        File file = new File(resDir + "/Config/LevelOutput/RuntimeFloor/" + floorName + ".json");
        if (!file.exists()) {
            return null;
        }
        FloorInfo floor;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8), 16384)) {
            floor = gson.fromJson(reader, FloorInfo.class);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
        if (floor == null) return null;

        var dimension = floor.getMainDimension();
        if (dimension != null && dimension.getGroupIndexList() != null && floor.getSimpleGroupList() != null) {
            for (int index : dimension.getGroupIndexList()) {
                if (index < 0 || index >= floor.getSimpleGroupList().size()) continue;
                FloorGroupSimpleInfo simpleGroup = floor.getSimpleGroupList().get(index);
                if (simpleGroup == null || simpleGroup.isIsDelete()) continue;

                File groupFile = Paths.get(resDir, simpleGroup.getGroupPath()).toFile();
                if (!groupFile.exists()) {
                    groupFile = Paths.get(resDir, simpleGroup.getGroupPath().replace("/RuntimeGroup", "/SharedRuntimeGroup")).toFile();
                    if (!groupFile.exists()) {
                        continue;
                    }
                }
                try (BufferedReader gr = new BufferedReader(new InputStreamReader(new FileInputStream(groupFile), StandardCharsets.UTF_8), 8192)) {
                    GroupInfo group = gson.fromJson(gr, GroupInfo.class);
                    if (group != null) {
                        group.setId(simpleGroup.getID());
                        floor.getGroups().put(group.getId(), group);
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }
        floor.onLoad();
        return floor;
    }

    private static void loadFloorInfos() {
        long timestamp = System.currentTimeMillis();
        File floorDir = new File(LunarCore.getConfig().getResourceDir() + "/Config/LevelOutput/RuntimeFloor/");
        if (!floorDir.exists()) {
            LunarCore.getLogger().warn("Floor infos are missing, please check your resources folder: {resources}/Config/LevelOutput/RuntimeFloor. Teleports and natural world spawns may not work!");
            return;
        }

        // Default low-memory mode: index available floor files (~50KB) and load floors lazily into GameData's bounded LRU cache.
        if (GameData.getFloorCacheLimit() > 0) {
            Set<String> available = new HashSet<>();
            for (var excel : GameData.getMapEntranceExcelMap().values()) {
                String name = "P" + excel.getPlaneID() + "_F" + excel.getFloorID();
                if (available.contains(name)) continue;
                File file = new File(floorDir, name + ".json");
                if (file.exists()) {
                    available.add(name);
                }
            }
            GameData.setIndexedFloorKeys(available);
            LunarCore.getLogger().info("Indexed {} floor infos (lazy LRU cache limit={}) in {} ms.",
                    available.size(), GameData.getFloorCacheLimit(), (System.currentTimeMillis() - timestamp));
            return;
        }

        // Legacy eager mode (when -Dlunarcore.floorCacheSize=0)
        LunarCore.getLogger().info("Loading floor infos eagerly... this may take a while.");
        for (var excel : GameData.getMapEntranceExcelMap().values()) {
            String name = "P" + excel.getPlaneID() + "_F" + excel.getFloorID();
            if (GameData.getFloorInfos().containsKey(name)) continue;
            FloorInfo floor = loadSingleFloorInfo(name);
            if (floor != null) {
                GameData.getFloorInfos().put(name, floor);
            }
        }
        LunarCore.getLogger().info("Loaded " + GameData.getFloorInfos().size() + " floor infos in " + (System.currentTimeMillis() - timestamp) + " ms.");
    }

    // Might be better to cache
    private static void loadMazeAbilities() {
        // Loaded configs count
        int count = 0;
        
        // Load summon unit configs
        for (var summonUnitExcel : GameData.getSummonUnitExcelMap().values()) {
            if (summonUnitExcel.isIsClient()) {
                count++;
                continue;
            }
            
            // Get file
            File file = new File(LunarCore.getConfig().getResourceDir() + "/" + summonUnitExcel.getJsonPath());
            if (!file.exists()) continue;
            
            try (FileReader reader = new FileReader(file)) {
                //LunarCore.getLogger().info("Loading summon unit config: " + file.getName());
                SummonUnitInfo info = gson.fromJson(reader, SummonUnitInfo.class);
                info.buildMazeSkillActions();
                
                summonUnitExcel.setInfo(info);
                count++;
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        
        // Notify the server owner if we are missing any files
        /*
        if (count < GameData.getSummonUnitExcelMap().size()) {
            LunarCore.getLogger().warn("Summon unit configs are missing, please check your resources folder: {resources}/Config/ConfigSummonUnit. Character summon techniques may not work!");
        }
        */
        
        // Reset loaded count
        count = 0;

        // Load maze abilities
        for (var avatarExcel : GameData.getAvatarExcelMap().values()) {
            // Get file
            String name = avatarExcel.getNameKey();
            File file = new File(LunarCore.getConfig().getResourceDir() + "/Config/ConfigAdventureAbility/LocalPlayer/LocalPlayer_" + name + "_Ability.json");
            if (!file.exists()) {
                LunarCore.getLogger().warn("Maze ability is missing for avatar {} (name key: {}).", avatarExcel.getId(), name);
                continue;
            }

            try (FileReader reader = new FileReader(file)) {
                SkillAbilityInfo avatarSkills = gson.fromJson(reader, SkillAbilityInfo.class);

                if (avatarSkills.parse(avatarExcel)) {
                    count++;
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        
        // Notify the server owner if we are missing any files
        if (count < GameData.getAvatarExcelMap().size()) {
            LunarCore.getLogger().warn("Maze abilities are missing, please check your resources folder: {resources}/Config/ConfigAdventureAbility/LocalPlayer. Character techniques may not work!");
        }

        // Done
        LunarCore.getLogger().info("Loaded " + count + " maze abilities for avatars.");
    }

}
