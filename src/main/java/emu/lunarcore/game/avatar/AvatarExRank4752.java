package emu.lunarcore.game.avatar;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.google.gson.JsonParser;
import emu.lunarcore.LunarCore;

/** Activated ExRank IDs only. Setting build data does not save or consume activation materials. */
public final class AvatarExRank4752 {
    private static Path loadedPath;
    private static Map<Integer, Integer> owners;

    private AvatarExRank4752() {}

    public static void validate(int avatarId, List<Integer> ids) {
        if (ids == null) throw new IllegalArgumentException("ExRank ids must be an array");
        if (avatarId <= 0) throw new IllegalArgumentException("Invalid ExRank avatar id");
        if (ids.isEmpty()) return;
        var definitions = definitions();
        var seen = new HashSet<Integer>();
        for (Integer id : ids) {
            if (id == null || !seen.add(id) || !Objects.equals(definitions.get(id), avatarId)) {
                throw new IllegalArgumentException("ExRank does not belong to avatar " + avatarId + ": " + id);
            }
        }
    }

    public static void set(BaseAvatar avatar, List<Integer> ids) {
        Objects.requireNonNull(avatar, "avatar");
        validate(avatar.getExcelId(), ids);
        avatar.getData().replaceExRankIds(ids);
    }

    public static List<Integer> get(BaseAvatar avatar) {
        return Objects.requireNonNull(avatar, "avatar").getData().getExRankIdList();
    }

    private static synchronized Map<Integer, Integer> definitions() {
        Path path = Path.of(LunarCore.getConfig().getResourceDir(), "ExcelOutput", "AvatarExRankConfig.json").toAbsolutePath().normalize();
        if (path.equals(loadedPath) && owners != null) return owners;
        Map<Integer, Integer> staged = new HashMap<>();
        try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            for (var value : JsonParser.parseReader(reader).getAsJsonArray()) {
                var row = value.getAsJsonObject();
                int id = row.get("PHFMCACHFIJ").getAsInt();
                int avatar = row.get("ACCJKGEKHKP").getAsInt();
                if (id <= 0 || avatar <= 0 || staged.putIfAbsent(id, avatar) != null) throw new IllegalArgumentException("Invalid native ExRank definition");
            }
            if (staged.isEmpty()) throw new IllegalArgumentException("Empty native ExRank definitions");
        } catch (Exception e) {
            throw new IllegalStateException("Could not load configured native ExRank definitions: " + path, e);
        }
        owners = Map.copyOf(staged); loadedPath = path;
        return owners;
    }
}
