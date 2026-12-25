package emu.lunarcore.server.http.srtools;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.regex.Pattern;

import com.google.gson.*;
import emu.lunarcore.GameConstants;
import emu.lunarcore.LunarCore;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.ItemExcel;
import emu.lunarcore.game.enums.ItemMainType;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.http.handlers.RegisterBridgeApi;
import io.javalin.Javalin;
import io.javalin.http.ContentType;
import io.javalin.http.Context;

/**
 * Seamless server-to-server bridge API for https://srtools.bassaps.com.
 *
 * Protected by the same X-Bassaps-Bridge-Secret / loopback-only policy as RegisterBridgeApi.
 * Reuses SrToolsData validation, backup, duplicate-prevention item mapping, and live packet sync.
 */
public final class SrToolsBridgeApi {
    private static final int MAX_REQUEST_BYTES = 4 * 1024 * 1024;
    private static final int MAX_BACKUPS_LISTED = 20;
    private static final Semaphore SLOTS = new Semaphore(4);
    private static final Pattern SAFE_BACKUP_ID = Pattern.compile("^[A-Za-z0-9._-]{1,120}$");

    private SrToolsBridgeApi() { }

    public static void register(Javalin app) {
        app.post("/bridge/srtools/state", SrToolsBridgeApi::handleState);
        app.post("/bridge/srtools/sync", SrToolsBridgeApi::handleSync);
        app.post("/bridge/srtools/backups", SrToolsBridgeApi::handleBackups);
        app.post("/bridge/srtools/backups/restore", SrToolsBridgeApi::handleRestore);
    }

    private static boolean authorize(Context ctx) {
        ctx.header("Cache-Control", "no-store");
        ctx.header("X-Content-Type-Options", "nosniff");
        var cfg = LunarCore.getConfig();
        var bridgeOpts = cfg == null ? null : cfg.getRegisterBridge();
        String supplied = ctx.header("X-Bassaps-Bridge-Secret");
        if (!RegisterBridgeApi.isAuthorizedBridgeRequest(ctx.req().getRemoteAddr(), supplied, bridgeOpts)) {
            sendError(ctx, 403, "Bridge request is not authorized");
            return false;
        }
        return true;
    }

    private static JsonObject readJson(Context ctx) throws IOException {
        if (ctx.req().getContentLengthLong() > MAX_REQUEST_BYTES) {
            throw new PayloadTooLargeException("Request exceeds 4 MiB");
        }
        byte[] bytes = ctx.req().getInputStream().readNBytes(MAX_REQUEST_BYTES + 1);
        if (bytes.length > MAX_REQUEST_BYTES) {
            throw new PayloadTooLargeException("Request exceeds 4 MiB");
        }
        String text = new String(bytes, StandardCharsets.UTF_8).trim();
        if (text.isEmpty()) return new JsonObject();
        JsonElement parsed = JsonParser.parseString(text);
        if (!parsed.isJsonObject()) throw new IllegalArgumentException("Body must be a JSON object");
        return parsed.getAsJsonObject();
    }

    private static int readUid(JsonObject body) {
        if (!body.has("uid") || !body.get("uid").isJsonPrimitive()) {
            throw new IllegalArgumentException("uid is required");
        }
        String raw = body.get("uid").getAsString().trim();
        if (!raw.matches("[1-9][0-9]{0,9}")) {
            throw new IllegalArgumentException("uid must be a positive integer");
        }
        long parsed = Long.parseLong(raw);
        if (parsed <= 0 || parsed > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("uid out of range");
        }
        return (int) parsed;
    }

    private static Path srtoolsDir(int uid) {
        return Path.of(LunarCore.getConfig().getDataDir(), "srtools", Integer.toString(uid))
                .toAbsolutePath()
                .normalize();
    }

    private static JsonObject buildSupportedCatalog() {
        JsonObject out = new JsonObject();
        JsonArray avatarIds = new JsonArray();
        GameData.getAvatarExcelMap().keySet().forEach((int id) -> avatarIds.add(id));
        JsonArray lcIds = new JsonArray();
        for (ItemExcel item : GameData.getItemExcelMap().values()) {
            if (item != null && item.getItemMainType() == ItemMainType.Equipment) {
                lcIds.add(item.getId());
            }
        }
        JsonArray relicSetIds = new JsonArray();
        GameData.getRelicSetExcelMap().keySet().forEach((int id) -> relicSetIds.add(id));
        out.add("supported_avatar_ids", avatarIds);
        out.add("supported_lightcone_ids", lcIds);
        out.add("supported_relic_set_ids", relicSetIds);
        return out;
    }

    private static void handleState(Context ctx) {
        if (!authorize(ctx)) return;
        try {
            JsonObject req = readJson(ctx);
            int uid = readUid(req);
            var gameServer = LunarCore.getGameServer();
            Player onlinePlayer = gameServer == null ? null : gameServer.getPlayerByUid(uid, false);
            boolean online = onlinePlayer != null && onlinePlayer.getSession() != null;
            boolean inBattle = online && (onlinePlayer.getBattle() != null || onlinePlayer.getInstance() != null);

            Path dir = srtoolsDir(uid);
            JsonObject data = new JsonObject();
            data.addProperty("uid", uid);
            data.addProperty("online", online);
            data.addProperty("in_battle", inBattle);
            data.addProperty("server_version", GameConstants.VERSION);

            JsonObject catalog = buildSupportedCatalog();
            data.add("supported_avatar_ids", catalog.get("supported_avatar_ids"));
            data.add("supported_lightcone_ids", catalog.get("supported_lightcone_ids"));
            data.add("supported_relic_set_ids", catalog.get("supported_relic_set_ids"));

            if (online) {
                synchronized (onlinePlayer) {
                    synchronized (onlinePlayer.getInventory()) {
                        data.add("freesr", SrToolsData.export(onlinePlayer, dir));
                    }
                }
            } else {
                // If offline, return the latest cached FreeSR snapshot when available
                Path cachedPath = dir.resolve("freesr-data.json");
                if (Files.isRegularFile(cachedPath)) {
                    data.add("freesr", SrToolsData.readObject(cachedPath));
                } else {
                    data.add("freesr", JsonNull.INSTANCE);
                }
            }

            sendOk(ctx, "OK", data);
        } catch (PayloadTooLargeException e) {
            sendError(ctx, 413, e.getMessage());
        } catch (JsonParseException | IllegalArgumentException e) {
            sendError(ctx, 400, "Invalid state request: " + safeMessage(e));
        } catch (Exception e) {
            LunarCore.getLogger().warn("SRTools bridge state failed ({})", e.getClass().getSimpleName());
            sendError(ctx, 500, "Failed to read player state");
        }
    }

    private static void handleSync(Context ctx) {
        if (!authorize(ctx)) return;
        boolean acquired = false;
        try {
            if (!(acquired = SLOTS.tryAcquire())) {
                sendError(ctx, 429, "SRTools bridge is busy");
                return;
            }
            JsonObject req = readJson(ctx);
            int uid = readUid(req);
            if (!req.has("data") || !req.get("data").isJsonObject()) {
                sendError(ctx, 400, "data must be a FreeSR JSON object");
                return;
            }
            var gameServer = LunarCore.getGameServer();
            Player player = gameServer == null ? null : gameServer.getPlayerByUid(uid, false);
            if (player == null || player.getSession() == null) {
                sendError(ctx, 409, "ゲームにログインしてから同期を実行してください。");
                return;
            }
            Path dir = srtoolsDir(uid);
            synchronized (player) {
                synchronized (player.getInventory()) {
                    if (player.getBattle() != null) {
                        sendError(ctx, 409, "戦闘中は同期できません。戦闘終了後に再実行してください。");
                        return;
                    }
                    if (player.getInstance() != null) {
                        sendError(ctx, 409, "挑戦コンテンツ参加中は同期できません。終了後に再実行してください。");
                        return;
                    }
                    SrToolsData.Plan plan = SrToolsData.validate(req.getAsJsonObject("data"), player, true);
                    SrToolsData.Result result = SrToolsData.apply(player, plan, dir);
                    JsonObject exported = SrToolsData.export(player, dir);

                    JsonObject data = new JsonObject();
                    data.addProperty("avatars", result.avatars());
                    data.addProperty("lightcones", result.lightcones());
                    data.addProperty("relics", result.relics());
                    data.addProperty("lineup_applied", result.lineupApplied());
                    String latestBackup = findLatestBackupId(dir.resolve("backups"));
                    if (latestBackup != null) data.addProperty("backup_id", latestBackup);
                    data.add("freesr", exported);
                    sendOk(ctx, "Synced", data);
                }
            }
        } catch (PayloadTooLargeException e) {
            sendError(ctx, 413, e.getMessage());
        } catch (UnsupportedOperationException e) {
            sendError(ctx, 422, e.getMessage());
        } catch (JsonParseException | IllegalArgumentException | IllegalStateException e) {
            sendError(ctx, 400, "Invalid sync payload: " + safeMessage(e));
        } catch (Exception e) {
            LunarCore.getLogger().warn("SRTools bridge sync failed ({})", e.getClass().getSimpleName());
            sendError(ctx, 500, "SRTools sync failed; pre-sync backup was retained.");
        } finally {
            if (acquired) SLOTS.release();
        }
    }

    private static void handleBackups(Context ctx) {
        if (!authorize(ctx)) return;
        try {
            JsonObject req = readJson(ctx);
            int uid = readUid(req);
            Path backupsDir = srtoolsDir(uid).resolve("backups");
            JsonArray list = new JsonArray();
            if (Files.isDirectory(backupsDir)) {
                List<Path> files = new ArrayList<>();
                try (var stream = Files.list(backupsDir)) {
                    stream.filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".json"))
                            .forEach(files::add);
                }
                files.sort(Comparator.comparingLong((Path p) -> {
                    try { return Files.getLastModifiedTime(p).toMillis(); } catch (IOException e) { return 0L; }
                }).reversed());

                for (int i = 0; i < Math.min(files.size(), MAX_BACKUPS_LISTED); i++) {
                    Path file = files.get(i);
                    JsonObject entry = new JsonObject();
                    entry.addProperty("id", file.getFileName().toString());
                    entry.addProperty("created_at", Instant.ofEpochMilli(Files.getLastModifiedTime(file).toMillis()).toString());
                    entry.addProperty("size_bytes", Files.size(file));
                    list.add(entry);
                }
            }
            JsonObject data = new JsonObject();
            data.add("backups", list);
            sendOk(ctx, "OK", data);
        } catch (PayloadTooLargeException e) {
            sendError(ctx, 413, e.getMessage());
        } catch (JsonParseException | IllegalArgumentException e) {
            sendError(ctx, 400, "Invalid backups request: " + safeMessage(e));
        } catch (Exception e) {
            LunarCore.getLogger().warn("SRTools bridge backups failed ({})", e.getClass().getSimpleName());
            sendError(ctx, 500, "Failed to list backups");
        }
    }

    private static void handleRestore(Context ctx) {
        if (!authorize(ctx)) return;
        boolean acquired = false;
        try {
            if (!(acquired = SLOTS.tryAcquire())) {
                sendError(ctx, 429, "SRTools bridge is busy");
                return;
            }
            JsonObject req = readJson(ctx);
            int uid = readUid(req);
            String backupId = req.has("backup_id") && req.get("backup_id").isJsonPrimitive()
                    ? req.get("backup_id").getAsString().trim() : "";
            if (!SAFE_BACKUP_ID.matcher(backupId).matches() || backupId.contains("..")) {
                sendError(ctx, 400, "Invalid backup_id");
                return;
            }

            var gameServer = LunarCore.getGameServer();
            Player player = gameServer == null ? null : gameServer.getPlayerByUid(uid, false);
            if (player == null || player.getSession() == null) {
                sendError(ctx, 409, "ゲームにログインしてから復元を実行してください。");
                return;
            }

            Path dir = srtoolsDir(uid);
            Path backupsDir = dir.resolve("backups").toAbsolutePath().normalize();
            Path target = backupsDir.resolve(backupId).toAbsolutePath().normalize();
            if (!target.startsWith(backupsDir) || !Files.isRegularFile(target)) {
                sendError(ctx, 404, "指定されたバックアップが見つかりません。");
                return;
            }

            JsonObject backupDoc = SrToolsData.readObject(target);
            synchronized (player) {
                synchronized (player.getInventory()) {
                    if (player.getBattle() != null || player.getInstance() != null) {
                        sendError(ctx, 409, "戦闘中・挑戦参加中は復元できません。終了後に再実行してください。");
                        return;
                    }
                    SrToolsData.Plan plan = SrToolsData.validate(backupDoc, player, true);
                    SrToolsData.Result result = SrToolsData.apply(player, plan, dir);
                    JsonObject exported = SrToolsData.export(player, dir);

                    JsonObject data = new JsonObject();
                    data.addProperty("avatars", result.avatars());
                    data.addProperty("lightcones", result.lightcones());
                    data.addProperty("relics", result.relics());
                    data.addProperty("lineup_applied", result.lineupApplied());
                    data.addProperty("backup_id", backupId);
                    data.add("freesr", exported);
                    sendOk(ctx, "Restored", data);
                }
            }
        } catch (PayloadTooLargeException e) {
            sendError(ctx, 413, e.getMessage());
        } catch (UnsupportedOperationException e) {
            sendError(ctx, 422, e.getMessage());
        } catch (JsonParseException | IllegalArgumentException | IllegalStateException e) {
            sendError(ctx, 400, "Invalid restore request: " + safeMessage(e));
        } catch (Exception e) {
            LunarCore.getLogger().warn("SRTools bridge restore failed ({})", e.getClass().getSimpleName());
            sendError(ctx, 500, "Backup restore failed");
        } finally {
            if (acquired) SLOTS.release();
        }
    }

    private static String findLatestBackupId(Path backupsDir) {
        if (!Files.isDirectory(backupsDir)) return null;
        try (var stream = Files.list(backupsDir)) {
            return stream
                    .filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".json"))
                    .max(Comparator.comparingLong(p -> {
                        try { return Files.getLastModifiedTime(p).toMillis(); } catch (IOException e) { return 0L; }
                    }))
                    .map(p -> p.getFileName().toString())
                    .orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    private static void sendOk(Context ctx, String message, JsonObject data) {
        JsonObject body = new JsonObject();
        body.addProperty("retcode", 0);
        body.addProperty("message", message);
        body.add("data", data);
        ctx.status(200);
        ctx.contentType(ContentType.APPLICATION_JSON);
        ctx.result(body.toString());
    }

    private static void sendError(Context ctx, int status, String message) {
        JsonObject body = new JsonObject();
        body.addProperty("retcode", status);
        body.addProperty("message", message);
        ctx.status(status);
        ctx.contentType(ContentType.APPLICATION_JSON);
        ctx.result(body.toString());
    }

    private static String safeMessage(Exception e) {
        return e instanceof JsonParseException || e instanceof IllegalStateException
                ? "Malformed JSON structure" : String.valueOf(e.getMessage());
    }

    private static final class PayloadTooLargeException extends RuntimeException {
        PayloadTooLargeException(String message) { super(message); }
    }
}
