package emu.lunarcore.server.http.srtools;

import java.io.IOException;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;

import com.google.gson.*;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.*;
import emu.lunarcore.game.avatar.*;
import emu.lunarcore.game.enums.ItemMainType;
import emu.lunarcore.game.inventory.*;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.player.lineup.PlayerLineup;
import emu.lunarcore.proto.PlayerSyncScNotifyOuterClass.PlayerSyncScNotify;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.send.PacketPlayerSyncScNotify;
import emu.lunarcore.server.packet.send.PacketSyncLineupNotify;

/** Validated FreeSR build merge. Unmentioned avatars, items and progress are retained. */
public final class SrToolsData {
    public record AvatarEdit(int id, int level, int promotion, int rank, int enhance,
                             Map<Integer, Integer> skills, List<Integer> exRanks) { }
    public record Affix(int id, int count, int step) { }
    public record ItemEdit(String key, int id, int level, int promotion, int rank,
                           int mainAffix, List<Affix> affixes, int avatar, boolean relic) { }
    public record LineupEdit(int index, int leader, List<Integer> avatars) { }
    public record Plan(JsonObject source, List<AvatarEdit> avatars, List<ItemEdit> items,
                       LineupEdit lineup, boolean equipmentPresent, boolean relicsPresent) { }
    public record Result(int avatars, int lightcones, int relics, boolean lineupApplied) { }

    private SrToolsData() { }

    public static Plan validate(JsonObject root, Player player) {
        return validate(root, player, false);
    }

    public static Plan validate(JsonObject root, Player player, boolean buildsOnly) {
        if (!buildsOnly) rejectBattleOverride(root);
        if (present(root, "loadout") && root.getAsJsonArray("loadout").size() > 0)
            throw unsupported("FreeSR loadout presets are not supported; no data was changed");
        JsonObject avatars = object(root, "avatars", true);
        if (avatars.size() > 512) throw invalid("Too many avatars");
        List<AvatarEdit> edits = new ArrayList<>();
        Set<Integer> avatarIds = new HashSet<>();
        for (var entry : avatars.entrySet()) {
            JsonObject row = asObject(entry.getValue(), "avatar");
            int id = integer(row, "avatar_id", 1, Integer.MAX_VALUE);
            if (!entry.getKey().equals(Integer.toString(id)) || !avatarIds.add(id))
                throw invalid("Avatar map key must match its unique avatar_id");
            AvatarExcel excel = GameData.getAvatarExcelMap().get(id);
            if (excel == null) throw invalid("Unknown current-version avatar: " + id);
            var path = GameData.getMultiplePathAvatarExcelMap().get(id);
            if (path != null && player.getAvatars().getMultiPathById(id) == null)
                throw unsupported("Avatar path is not initialized: " + id);
            int level = integer(row, "level", 1, 80);
            int promotion = integer(row, "promotion", 0, excel.getMaxPromotion());
            var promo = GameData.getAvatarPromotionExcelMap().get(id, promotion);
            if (promo == null || level > promo.getMaxLevel()) throw invalid("Avatar level exceeds its promotion: " + id);
            JsonObject data = object(row, "data", true);
            int rank = integer(data, "rank", 0, excel.getMaxRank());
            int enhance = present(row, "enhanced_id") ? integer(row, "enhanced_id", 0, 65535) : 0;
            List<Integer> exRanks = null;
            JsonArray ranks = array(data, "ex_rank_id_list", false);
            if (ranks != null) {
                if (ranks.size() > 16) throw invalid("Too many ExRanks");
                List<Integer> ids = new ArrayList<>();
                for (JsonElement value : ranks) ids.add(number(value, "ExRank ID", 1, Integer.MAX_VALUE));
                AvatarExRank4752.validate(id, ids);
                exRanks = List.copyOf(ids);
            }
            if (!buildsOnly && present(row, "techniques") && row.getAsJsonArray("techniques").size() != 0)
                throw unsupported("Technique battle overrides are not implemented; no data was changed");
            Map<Integer, Integer> skills = new TreeMap<>();
            for (var initial : excel.getDefaultSkillTrees()) {
                if (initial.getEnhancedID() == enhance && initial.getAnchorId() > 0)
                    skills.put(initial.getAnchorId(), initial.getLevel());
            }
            Set<Integer> declaredAnchors = new HashSet<>();
            JsonObject points = object(data, "skills", false);
            if (points != null) {
                if (points.size() > 256) throw invalid("Too many skill points");
                for (var skill : points.entrySet()) {
                    int point = decimalKey(skill.getKey(), "skill point");
                    int value = number(skill.getValue(), "skill level", 0, 100);
                    if (value == 0) continue;
                    var config = GameData.getAvatarSkillTreeExcelMap().get(point, value);
                    if (config == null || config.getAvatarID() != id || config.getEnhancedID() != enhance)
                        throw invalid("Unknown skill point/level for avatar: " + point);
                    if (config.getAnchorId() <= 0 || !declaredAnchors.add(config.getAnchorId()))
                        throw invalid("Duplicate or unsupported skill anchor: " + point);
                    skills.put(config.getAnchorId(), value);
                }
            }
            JsonObject anchors = object(data, "skills_by_anchor_type", false);
            if (points == null && anchors == null)
                throw invalid("Missing skills or skills_by_anchor_type");
            if (anchors != null) {
                if (anchors.size() > 256) throw invalid("Too many skill anchors");
                for (var skill : anchors.entrySet()) {
                    int anchor = decimalKey(skill.getKey(), "skill anchor");
                    int value = number(skill.getValue(), "skill level", 0, 100);
                    if (value == 0) continue;
                    if (GameData.getAvatarSkilltree(id, enhance, anchor, value) == null)
                        throw invalid("Unknown current-version skill anchor/level: " + anchor);
                    Integer previous = skills.get(anchor);
                    if (declaredAnchors.contains(anchor) && previous != null && previous != value)
                        throw invalid("Conflicting skill point and anchor levels");
                    skills.put(anchor, value);
                }
            }
            if (enhance != 0 && excel.getDefaultSkillTrees().stream().noneMatch(x -> x.getEnhancedID() == enhance)
                    && skills.isEmpty()) throw invalid("Unknown enhancement for avatar: " + id);
            if (!buildsOnly && ((present(row, "sp_max") && integer(row, "sp_max", 0, 100000) > 0)
                    || (present(row, "sp_value") && integer(row, "sp_value", 0, 100000) > 0)))
                throw unsupported("Energy battle overrides are not implemented; use the explicit builds-only connection");
            edits.add(new AvatarEdit(id, level, promotion, rank, enhance, Map.copyOf(skills), exRanks));
        }
        List<ItemEdit> items = new ArrayList<>();
        Set<String> externalKeys = new HashSet<>();
        Set<String> equippedSlots = new HashSet<>();
        for (boolean relic : new boolean[] {false, true}) {
            String name = relic ? "relics" : "lightcones";
            JsonArray rows = array(root, name, false);
            if (rows == null) continue;
            if (rows.size() > 4096) throw invalid("Too many " + name);
            for (JsonElement element : rows) {
                JsonObject row = asObject(element, name);
                int id = integer(row, relic ? "relic_id" : "item_id", 1, Integer.MAX_VALUE);
                int external = integer(row, "internal_uid", 0, Integer.MAX_VALUE);
                int owner = integer(row, "equip_avatar", 0, Integer.MAX_VALUE);
                ItemExcel excel = GameData.getItemExcelMap().get(id);
                if (excel == null || excel.getItemMainType() != (relic ? ItemMainType.Relic : ItemMainType.Equipment))
                    throw invalid("Unknown current-version equipment item: " + id);
                if (owner > 0 && !avatarIds.contains(owner) && player.getAvatarById(owner) == null)
                    throw invalid("Equipment target is not owned or in this import: " + owner);
                String key = name + ":" + external + ":" + owner;
                if (!externalKeys.add(name + ":" + external)) throw invalid("Duplicate external equipment UID");
                if (owner > 0 && !equippedSlots.add(owner + ":" + excel.getEquipSlot()))
                    throw invalid("Multiple imported items target the same avatar slot");
                int level, promotion = 0, rank = 0, main = 0;
                List<Affix> affixes = new ArrayList<>();
                if (relic) {
                    RelicExcel config = excel.getRelicExcel();
                    if (config == null) throw invalid("Relic configuration is unavailable: " + id);
                    level = integer(row, "level", 0, config.getMaxLevel());
                    main = integer(row, "main_affix_id", 1, Integer.MAX_VALUE);
                    if (GameData.getRelicMainAffixExcelMap().get(config.getMainAffixGroup(), main) == null)
                        throw invalid("Invalid main affix for relic: " + id);
                    JsonArray subs = array(row, "sub_affixes", true);
                    if (subs.size() > 4) throw invalid("A relic has at most four sub affixes");
                    for (JsonElement sub : subs) {
                        JsonObject value = asObject(sub, "sub affix");
                        int affix = integer(value, "sub_affix_id", 1, Integer.MAX_VALUE);
                        var subConfig = GameData.getRelicSubAffixExcelMap().get(config.getSubAffixGroup(), affix);
                        if (subConfig == null) throw invalid("Invalid relic sub affix for its native group");
                        // Explicit private-server build values; this is not an official roll-count limit.
                        int count = integer(value, "count", 0, 40);
                        int step = integer(value, "step", 0, Math.multiplyExact(40, subConfig.getStepNum()));
                        affixes.add(new Affix(affix, count, step));
                    }
                } else {
                    EquipmentExcel config = excel.getEquipmentExcel();
                    if (config == null) throw invalid("Light cone configuration is unavailable: " + id);
                    level = integer(row, "level", 1, 80);
                    promotion = integer(row, "promotion", 0, config.getMaxPromotion());
                    rank = integer(row, "rank", 1, config.getMaxRank());
                    var promo = GameData.getEquipmentPromotionExcelMap().get(id, promotion);
                    if (promo == null || level > promo.getMaxLevel()) throw invalid("Light cone level exceeds promotion");
                }
                items.add(new ItemEdit(key, id, level, promotion, rank, main, List.copyOf(affixes), owner, relic));
            }
        }
        LineupEdit lineup = null;
        JsonObject lineupJson = object(root, "lineup", false);
        if (lineupJson != null) {
            int index = integer(lineupJson, "index", 0, player.getLineupManager().getLineups().length - 1);
            JsonArray ids = array(lineupJson, "avatar_ids", true);
            if (ids.size() < 1 || ids.size() > 4) throw invalid("Lineup must contain one to four avatars");
            List<Integer> selected = new ArrayList<>();
            Set<Integer> baseIds = new HashSet<>();
            for (JsonElement value : ids) {
                int id = number(value, "lineup avatar", 1, Integer.MAX_VALUE);
                var path = GameData.getMultiplePathAvatarExcelMap().get(id);
                int base = path == null ? id : path.getBaseAvatarID();
                if (!baseIds.add(base) || (!avatarIds.contains(id) && player.getAvatarById(id) == null))
                    throw invalid("Lineup contains an unavailable or duplicate avatar");
                // A lineup references the owned base avatar, not an implicit path change.
                selected.add(base);
            }
            lineup = new LineupEdit(index, integer(lineupJson, "leader", 0, ids.size() - 1), List.copyOf(selected));
        }
        return new Plan(root.deepCopy(), List.copyOf(edits), List.copyOf(items), lineup,
                present(root, "lightcones"), present(root, "relics"));
    }

    public static Result apply(Player player, Plan plan, Path directory) throws IOException {
        JsonObject mapping = readObject(directory.resolve("item-map.json"));
        if (!mapping.has("format_version")) mapping.addProperty("format_version", 1);
        if (mapping.get("format_version").getAsInt() != 1) throw new IOException("Unsupported SRTools item map");
        JsonObject mapped = object(mapping, "items", false);
        if (mapped == null) { mapped = new JsonObject(); mapping.add("items", mapped); }
        Map<String, GameItem> byObjectId = new TreeMap<>();
        for (GameItem item : player.getInventory().getItems().values()) {
            if (item.getId() != null) byObjectId.put(item.getId().toHexString(), item);
        }
        Map<ItemEdit, GameItem> bound = new LinkedHashMap<>();
        Set<GameItem> used = Collections.newSetFromMap(new IdentityHashMap<>());
        int newRelics = 0, newEquipment = 0;
        for (ItemEdit edit : plan.items()) {
            GameItem item = mapped.has(edit.key()) ? byObjectId.get(mapped.get(edit.key()).getAsString()) : null;
            if (item != null && (item.getItemId() != edit.id() || !compatibleOwner(item, edit.avatar()))) item = null;
            if (item == null && edit.avatar() > 0) {
                BaseAvatar avatar = player.getAvatars().getBaseAvatarById(edit.avatar());
                GameItem equipped = avatar == null ? null : avatar.getEquipBySlot(GameData.getItemExcelMap().get(edit.id()).getEquipSlot());
                if (equipped != null && equipped.getItemId() == edit.id()) item = equipped;
            }
            if (item == null) {
                for (GameItem existing : byObjectId.values()) {
                    if (!existing.isEquipped() && !used.contains(existing) && matches(existing, edit)) { item = existing; break; }
                }
            }
            if (item != null && !used.add(item)) throw invalid("An existing item was selected twice");
            if (item == null) { if (edit.relic()) newRelics++; else newEquipment++; }
            bound.put(edit, item);
        }
        var inventory = player.getInventory();
        if (newRelics > inventory.getTabByItemType(ItemMainType.Relic).getAvailableCapacity()
                || newEquipment > inventory.getTabByItemType(ItemMainType.Equipment).getAvailableCapacity())
            throw invalid("Not enough inventory capacity; no data was changed");

        Files.createDirectories(directory.resolve("backups"));
        JsonObject backup = export(player, directory);
        backup.add("srtools_item_map", mapping.deepCopy());
        Files.writeString(directory.resolve("backups").resolve(Instant.now().toEpochMilli() + "-" + UUID.randomUUID() + ".json"),
                backup.toString(), StandardOpenOption.CREATE_NEW);

        Set<GameAvatar> changed = new LinkedHashSet<>();
        List<BaseAvatar> changedPaths = new ArrayList<>();
        for (AvatarEdit edit : plan.avatars()) {
            GameAvatar avatar = player.getAvatarById(edit.id());
            if (avatar == null) {
                var path = GameData.getMultiplePathAvatarExcelMap().get(edit.id());
                int baseId = path == null ? edit.id() : path.getBaseAvatarID();
                avatar = new GameAvatar(baseId);
                if (!player.getAvatars().addAvatar(avatar)) throw new IOException("Could not add validated avatar");
            }
            BaseAvatar path = player.getAvatars().getBaseAvatarById(edit.id());
            avatar.setLevel(edit.level());
            avatar.setPromotion(edit.promotion());
            path.getData().setRank(edit.rank());
            path.getData().setEnhanceId(edit.enhance());
            if (edit.exRanks() != null) AvatarExRank4752.set(path, edit.exRanks());
            path.getData().getSkillTree().clear();
            path.getData().getSkillTree().putAll(edit.skills());
            if (path instanceof AvatarMultiPath multi) multi.save();
            avatar.save();
            changed.add(avatar);
            changedPaths.add(path);
        }
        // Only the explicitly imported avatars have absent loadout slots cleared.
        // Their old equipment stays in inventory; other avatars are untouched.
        for (AvatarEdit edit : plan.avatars()) {
            BaseAvatar avatar = player.getAvatars().getBaseAvatarById(edit.id());
            for (GameItem item : new ArrayList<>(avatar.getEquips().values())) {
                boolean includedCategory = item.getItemMainType() == ItemMainType.Relic ? plan.relicsPresent() : plan.equipmentPresent();
                if (includedCategory && plan.items().stream().noneMatch(x -> x.avatar() == edit.id()
                        && GameData.getItemExcelMap().get(x.id()).getEquipSlot() == item.getEquipSlot()))
                    avatar.unequipItem(item.getEquipSlot());
            }
        }
        List<GameItem> changedItems = new ArrayList<>();
        int relics = 0, lightcones = 0;
        for (var entry : bound.entrySet()) {
            ItemEdit edit = entry.getKey();
            GameItem item = entry.getValue();
            boolean fresh = item == null;
            if (fresh) item = new GameItem(GameData.getItemExcelMap().get(edit.id()), 1, edit.mainAffix());
            item.setLevel(edit.level());
            item.setPromotion(edit.promotion());
            item.setRank(edit.rank());
            if (edit.relic()) {
                item.setMainAffix(edit.mainAffix());
                item.resetSubAffixes();
                for (Affix affix : edit.affixes()) {
                    GameItemSubAffix sub = new GameItemSubAffix();
                    sub.setId(affix.id()); sub.setCount(affix.count()); sub.setStep(affix.step());
                    item.addSubAffix(sub);
                }
                relics++;
            } else lightcones++;
            if (fresh && !inventory.addItem(item)) throw new IOException("Could not add validated equipment");
            item.save();
            if (edit.avatar() > 0) player.getAvatars().getBaseAvatarById(edit.avatar()).equipItem(item);
            mapped.addProperty(edit.key(), item.getId().toHexString());
            changedItems.add(item);
        }
        if (plan.lineup() != null) {
            LineupEdit edit = plan.lineup();
            PlayerLineup lineup = player.getLineupManager().getLineupByIndex(edit.index());
            lineup.getAvatars().clear(); lineup.getAvatars().addAll(edit.avatars()); lineup.setLeader(edit.leader());
            lineup.save();
            if (lineup == player.getCurrentLineup()) player.getScene().syncLineup();
            player.sendPacket(new PacketSyncLineupNotify(lineup));
        }
        player.save();
        var sync = PlayerSyncScNotify.newInstance();
        for (GameAvatar avatar : changed) sync.getMutableAvatarSync().addAvatarList(avatar.toProto());
        for (BaseAvatar path : changedPaths) {
            sync.getMutableAvatarSync().addAvatarPathInfoList(path instanceof AvatarMultiPath multi
                    ? multi.toPathInfoProto() : ((GameAvatar) path).toPathInfoProto());
        }
        BasePacket notify = new BasePacket(CmdId.PlayerSyncScNotify); notify.setData(sync); player.sendPacket(notify);
        if (!changedItems.isEmpty()) player.sendPacket(new PacketPlayerSyncScNotify(changedItems));
        player.sendPacket(new PacketSyncLineupNotify(player.getCurrentLineup()));
        atomicWrite(directory.resolve("item-map.json"), mapping);
        atomicWrite(directory.resolve("last-request.json"), plan.source());
        atomicWrite(directory.resolve("freesr-data.json"), export(player, directory));
        return new Result(plan.avatars().size(), lightcones, relics, plan.lineup() != null);
    }

    private static boolean compatibleOwner(GameItem item, int avatar) {
        return !item.isEquipped() || (item.getEquipAvatar() != null && item.getEquipAvatar().getExcelId() == avatar);
    }

    private static boolean matches(GameItem item, ItemEdit edit) {
        if (item.getItemId() != edit.id() || item.getLevel() != edit.level() || item.getPromotion() != edit.promotion()
                || item.getRank() != edit.rank() || item.getMainAffix() != edit.mainAffix()) return false;
        var actual = item.getSubAffixes();
        if ((actual == null ? 0 : actual.size()) != edit.affixes().size()) return false;
        for (int i = 0; i < edit.affixes().size(); i++) {
            Affix wanted = edit.affixes().get(i);
            var value = actual.get(i);
            if (value.getId() != wanted.id() || value.getCount() != wanted.count() || value.getStep() != wanted.step()) return false;
        }
        return true;
    }

    public static JsonObject export(Player player, Path directory) throws IOException {
        JsonObject cached = readObject(directory.resolve("last-request.json"));
        JsonObject root = new JsonObject();
        JsonObject avatars = new JsonObject();
        Map<Integer, BaseAvatar> paths = new TreeMap<>();
        for (GameAvatar avatar : player.getAvatars()) if (!avatar.hasMultiPath()) paths.put(avatar.getAvatarId(), avatar);
        for (AvatarMultiPath path : player.getAvatars().getMultiPaths().values())
            if (player.getAvatarById(path.getExcelId()) != null) paths.put(path.getExcelId(), path);
        for (var entry : paths.entrySet()) {
            int id = entry.getKey(); BaseAvatar path = entry.getValue(); GameAvatar avatar = player.getAvatarById(id);
            JsonObject row = new JsonObject(); row.addProperty("owner_uid", player.getUid()); row.addProperty("avatar_id", id);
            row.addProperty("level", avatar.getLevel()); row.addProperty("promotion", avatar.getPromotion());
            row.addProperty("enhanced_id", path.getEnhanceId());
            JsonObject data = new JsonObject(); data.addProperty("rank", path.getData().getRank());
            JsonArray exRanks = new JsonArray(); AvatarExRank4752.get(path).forEach(exRanks::add);
            data.add("ex_rank_id_list", exRanks);
            JsonObject skills = new JsonObject(); JsonObject anchors = new JsonObject();
            for (var skill : path.getData().getSkillTree().int2IntEntrySet()) {
                anchors.addProperty(Integer.toString(skill.getIntKey()), skill.getIntValue());
                var config = GameData.getAvatarSkilltree(id, path.getEnhanceId(), skill.getIntKey(), skill.getIntValue());
                if (config != null) skills.addProperty(Integer.toString(config.getPointID()), skill.getIntValue());
            }
            data.add("skills", skills); data.add("skills_by_anchor_type", anchors); row.add("data", data);
            row.add("techniques", new JsonArray()); row.addProperty("sp_value", avatar.getCurrentSp(player.getCurrentLineup()));
            row.addProperty("sp_max", avatar.getMaxSp()); avatars.add(Integer.toString(id), row);
        }
        JsonArray lightcones = new JsonArray(); JsonArray relics = new JsonArray();
        for (GameItem item : player.getInventory().getItems().values()) {
            boolean relic = item.getItemMainType() == ItemMainType.Relic;
            if (!relic && item.getItemMainType() != ItemMainType.Equipment) continue;
            JsonObject row = new JsonObject(); row.addProperty("internal_uid", item.getInternalUid());
            row.addProperty("level", item.getLevel()); row.addProperty("equip_avatar", item.getEquipAvatar() == null ? 0 : item.getEquipAvatar().getExcelId());
            if (relic) {
                row.addProperty("relic_id", item.getItemId()); row.addProperty("relic_set_id", item.getExcel().getRelicExcel().getSetId());
                row.addProperty("main_affix_id", item.getMainAffix()); JsonArray subs = new JsonArray();
                if (item.getSubAffixes() != null) for (var sub : item.getSubAffixes()) {
                    JsonObject value = new JsonObject(); value.addProperty("sub_affix_id", sub.getId());
                    value.addProperty("count", sub.getCount()); value.addProperty("step", sub.getStep()); subs.add(value);
                }
                row.add("sub_affixes", subs); relics.add(row);
            } else {
                row.addProperty("item_id", item.getItemId()); row.addProperty("rank", item.getRank());
                row.addProperty("promotion", item.getPromotion()); lightcones.add(row);
            }
        }
        root.add("avatars", avatars); root.add("lightcones", lightcones); root.add("relics", relics);
        root.add("battle_config", cached.has("battle_config") ? cached.get("battle_config").deepCopy() : new JsonObject());
        JsonArray lineups = new JsonArray();
        for (PlayerLineup lineup : player.getLineupManager().getLineups()) {
            if (lineup == null) continue;
            JsonObject row = new JsonObject(); row.addProperty("index", lineup.getIndex()); row.addProperty("leader", lineup.getLeader());
            JsonArray ids = new JsonArray(); lineup.getAvatars().forEach(ids::add); row.add("avatar_ids", ids); lineups.add(row);
        }
        root.add("lineups", lineups);
        return root;
    }

    private static void rejectBattleOverride(JsonObject root) {
        JsonObject battle = object(root, "battle_config", false);
        if (battle == null) return;
        for (String key : List.of("stage_id", "cycle_count", "path_resonance_id"))
            if (present(battle, key) && integer(battle, key, 0, Integer.MAX_VALUE) != 0)
                throw unsupported("Battle overrides are not supported by this endpoint. Clear the SRTools battle selection before syncing builds; no data was changed");
        for (String key : List.of("blessings", "custom_stats", "monsters")) {
            JsonArray values = array(battle, key, false);
            if (values != null && !values.isEmpty())
                throw unsupported("Battle overrides are not supported by this endpoint; no data was changed");
        }
    }

    public static JsonObject readObject(Path path) throws IOException {
        if (!Files.exists(path)) return new JsonObject();
        if (Files.size(path) > 8388608) throw new IOException("SRTools state is too large");
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    public static void atomicWrite(Path path, JsonObject value) throws IOException {
        Files.createDirectories(path.getParent());
        Path temporary = Files.createTempFile(path.getParent(), ".srtools-", ".tmp");
        try {
            Files.writeString(temporary, value.toString());
            try { Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException e) { Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temporary); }
    }

    private static boolean present(JsonObject root, String name) { return root.has(name) && !root.get(name).isJsonNull(); }
    private static JsonObject asObject(JsonElement value, String name) {
        if (value == null || !value.isJsonObject()) throw invalid(name + " must be an object");
        return value.getAsJsonObject();
    }
    private static JsonObject object(JsonObject root, String name, boolean required) {
        if (!present(root, name)) { if (required) throw invalid("Missing " + name); return null; }
        return asObject(root.get(name), name);
    }
    private static JsonArray array(JsonObject root, String name, boolean required) {
        if (!present(root, name)) { if (required) throw invalid("Missing " + name); return null; }
        if (!root.get(name).isJsonArray()) throw invalid(name + " must be an array");
        return root.getAsJsonArray(name);
    }
    private static int integer(JsonObject row, String name, int min, int max) { return number(row.get(name), name, min, max); }
    private static int number(JsonElement value, String name, int min, int max) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) throw invalid(name + " must be an integer");
        String text = value.getAsString();
        if (!text.matches("0|[1-9][0-9]{0,9}")) throw invalid(name + " must be a nonnegative integer");
        long result = Long.parseLong(text);
        if (result < min || result > max) throw invalid(name + " is outside the supported range");
        return (int) result;
    }
    private static int decimalKey(String value, String name) {
        if (!value.matches("[1-9][0-9]{0,9}")) throw invalid("Invalid " + name);
        long result = Long.parseLong(value);
        if (result > Integer.MAX_VALUE) throw invalid("Invalid " + name);
        return (int) result;
    }
    private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
    private static UnsupportedOperationException unsupported(String message) { return new UnsupportedOperationException(message); }
}
