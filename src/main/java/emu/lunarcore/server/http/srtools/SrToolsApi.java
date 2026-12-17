package emu.lunarcore.server.http.srtools;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.Semaphore;

import com.google.gson.*;
import emu.lunarcore.LunarCore;
import emu.lunarcore.game.account.Account;
import emu.lunarcore.game.player.Player;
import io.javalin.Javalin;
import io.javalin.http.Context;

/** Explicit loopback-only March7thHoney-compatible SRTools endpoint. */
public final class SrToolsApi {
    public static final String ORIGIN = "https://srtools.punklorde.org";
    private static final int MAX_REQUEST = 4 * 1024 * 1024;
    private static final Semaphore SLOTS = new Semaphore(2);

    private SrToolsApi() { }

    public static void register(Javalin app) {
        app.options("/sr-tools", ctx -> preflight(ctx));
        app.options("/sr-tools-export", ctx -> preflight(ctx));
        app.options("/sr-tools/export", ctx -> preflight(ctx));
        app.options("/builds-only", ctx -> preflight(ctx));
        app.options("/builds-only/", ctx -> preflight(ctx));
        app.options("/builds-only/sr-tools", ctx -> preflight(ctx));
        app.options("/builds-only/sr-tools/export", ctx -> preflight(ctx));
        app.options("/builds-only/sr-tools-export", ctx -> preflight(ctx));
        app.post("/sr-tools", ctx -> handle(ctx, false, false));
        app.post("/sr-tools-export", ctx -> handle(ctx, true, false));
        app.post("/sr-tools/export", ctx -> handle(ctx, true, false));
        app.post("/builds-only", ctx -> handle(ctx, false, true));
        app.post("/builds-only/", ctx -> handle(ctx, false, true));
        app.post("/builds-only/sr-tools", ctx -> handle(ctx, false, true));
        app.post("/builds-only/sr-tools/export", ctx -> handle(ctx, true, true));
        app.post("/builds-only/sr-tools-export", ctx -> handle(ctx, true, true));
    }

    private static void preflight(Context ctx) {
        try {
            if (!allowRequest(ctx)) return;
            ctx.header("Access-Control-Allow-Methods", "POST, OPTIONS");
            ctx.header("Access-Control-Allow-Headers", "Content-Type");
            if ("true".equals(ctx.header("Access-Control-Request-Private-Network")))
                ctx.header("Access-Control-Allow-Private-Network", "true");
            ctx.status(204);
        } catch (Exception e) { response(ctx, 403, "Local SRTools connection is not allowed"); }
    }

    private static boolean allowRequest(Context ctx) throws Exception {
        ctx.header("Cache-Control", "no-store");
        ctx.header("X-Content-Type-Options", "nosniff");
        if (!LunarCore.getConfig().getSrTools().isEnabled()) {
            response(ctx, 503, "SRTools is disabled in server configuration"); return false;
        }
        boolean allowRemote = isRemoteAllowed();
        if (!allowRemote) {
            if (!InetAddress.getByName(ctx.req().getRemoteAddr()).isLoopbackAddress()) {
                response(ctx, 403, "SRTools is available only on this computer"); return false;
            }
            URI authority = URI.create("http://" + ctx.req().getHeader("Host"));
            String host = authority.getHost();
            if (host == null || !(host.equals("127.0.0.1") || host.equalsIgnoreCase("localhost")
                    || host.equals("[::1]") || host.equals("::1")) || authority.getUserInfo() != null
                    || authority.getPort() != ctx.req().getLocalPort() || !authority.getRawPath().isEmpty()
                    || authority.getRawQuery() != null || authority.getRawFragment() != null) {
                response(ctx, 403, "Invalid local Host header"); return false;
            }
        } else {
            String hostHeader = ctx.req().getHeader("Host");
            if (hostHeader == null || hostHeader.isBlank()) {
                response(ctx, 403, "Invalid Host header"); return false;
            }
            URI authority = URI.create("http://" + hostHeader);
            if (authority.getHost() == null || authority.getUserInfo() != null
                    || !authority.getRawPath().isEmpty()
                    || authority.getRawQuery() != null || authority.getRawFragment() != null) {
                response(ctx, 403, "Invalid Host header"); return false;
            }
        }
        String origin = ctx.header("Origin");
        if (origin != null && !origin.equals(ORIGIN)) {
            response(ctx, 403, "SRTools origin is not allowed"); return false;
        }
        if (origin != null) {
            ctx.header("Access-Control-Allow-Origin", ORIGIN);
            ctx.header("Vary", "Origin");
        }
        if (ctx.queryString() != null && !ctx.queryString().isEmpty()) {
            response(ctx, 400, "Credentials and data must be sent in the JSON body"); return false;
        }
        return true;
    }

    private static void handle(Context ctx, boolean export, boolean buildsOnly) {
        boolean acquired = false;
        try {
            if (!allowRequest(ctx)) return;
            String contentType = ctx.contentType();
            if (contentType == null || !contentType.split(";", 2)[0].trim().equalsIgnoreCase("application/json")) {
                response(ctx, 415, "Content-Type application/json is required"); return;
            }
            if (!(acquired = SLOTS.tryAcquire())) { response(ctx, 429, "SRTools is busy"); return; }
            if (ctx.req().getContentLengthLong() > MAX_REQUEST) { response(ctx, 413, "Request exceeds 4 MiB"); return; }
            byte[] bytes = ctx.req().getInputStream().readNBytes(MAX_REQUEST + 1);
            if (bytes.length > MAX_REQUEST) { response(ctx, 413, "Request exceeds 4 MiB"); return; }
            JsonObject request = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!request.has("username") || !request.get("username").isJsonPrimitive()
                    || !request.get("username").getAsJsonPrimitive().isString()) {
                response(ctx, 400, "username must be the game UID or account username"); return;
            }
            String username = request.get("username").getAsString().trim();
            if (username.isEmpty() || username.length() > 64 || !isValidUsernameToken(username)) {
                response(ctx, 400, "username must be the game UID or account username"); return;
            }
            if (!request.has("password") || !request.get("password").isJsonPrimitive()
                    || !request.get("password").getAsJsonPrimitive().isString()) {
                response(ctx, 401, "Invalid SRTools username/UID or access password"); return;
            }
            String password = request.get("password").getAsString();
            var gameServer = LunarCore.getGameServer();
            Player player = null;
            Account account = null;
            int uid = 0;
            if (username.matches("[1-9][0-9]{0,9}") && Long.parseLong(username) <= Integer.MAX_VALUE) {
                uid = Integer.parseInt(username);
                player = gameServer == null ? null : gameServer.getPlayerByUid(uid, false);
                if (player != null && player.getAccount() != null) {
                    account = player.getAccount();
                } else if (LunarCore.getAccountDatabase() != null) {
                    Player offline = gameServer == null ? null : gameServer.getPlayerByUid(uid, true);
                    if (offline != null && offline.getAccountUid() != null) {
                        account = LunarCore.getAccountDatabase().getObjectByField(Account.class, "_id", offline.getAccountUid());
                    }
                    if (account == null) {
                        account = LunarCore.getAccountDatabase().getObjectByField(Account.class, "reservedPlayerUid", uid);
                    }
                }
            } else if (LunarCore.getAccountDatabase() != null) {
                account = LunarCore.getAccountDatabase().getObjectByField(Account.class, "username", username);
                if (account != null) {
                    if (gameServer != null) {
                        player = gameServer.getOnlinePlayerByAccountId(account.getUid());
                    }
                    if (player != null) {
                        uid = player.getUid();
                    } else if (account.getReservedPlayerUid() > 0) {
                        uid = account.getReservedPlayerUid();
                    }
                }
            }

            boolean authenticated;
            if (account != null && account.hasPassword()) {
                authenticated = account.verifyPassword(password);
            } else if (uid > 0) {
                authenticated = SrToolsAuth.verify(
                        Path.of(LunarCore.getConfig().getSrTools().getCredentialFile()), uid, password);
            } else {
                authenticated = false;
            }
            if (!authenticated) {
                response(ctx, 401, "Invalid SRTools username/UID or access password"); return;
            }
            if (player == null || player.getSession() == null) { response(ctx, 409, "Log in to this game account first"); return; }
            Path directory = Path.of(LunarCore.getConfig().getDataDir(), "srtools", Integer.toString(player.getUid())).toAbsolutePath().normalize();
            synchronized (player) {
                synchronized (player.getInventory()) {
                    if (export) {
                        JsonObject data = SrToolsData.export(player, directory);
                        ctx.header("Content-Disposition", "attachment; filename=freesr-data.json");
                        ctx.contentType("application/json"); ctx.result(data.toString()); return;
                    }
                    if (!request.has("data") || request.get("data").isJsonNull()) {
                        response(ctx, 200, "Connected. Character and equipment sync is available; battle overrides are unsupported."); return;
                    }
                    if (!request.get("data").isJsonObject()) { response(ctx, 400, "data must be a FreeSR object"); return; }
                    if (player.getBattle() != null) { response(ctx, 409, "Finish the battle before syncing builds"); return; }
                    if (player.getInstance() != null) { response(ctx, 409, "Leave the active challenge before syncing builds"); return; }
                    boolean effectiveBuildsOnly = buildsOnly || LunarCore.getConfig().getSrTools().isBuildsOnly();
                    SrToolsData.Plan plan = SrToolsData.validate(request.getAsJsonObject("data"), player, effectiveBuildsOnly);
                    SrToolsData.Result result = SrToolsData.apply(player, plan, directory);
                    JsonObject body = new JsonObject(); body.addProperty("status", 200);
                    body.addProperty("message", "Character and equipment builds synced successfully.");
                    body.addProperty("avatars", result.avatars()); body.addProperty("lightcones", result.lightcones());
                    body.addProperty("relics", result.relics()); body.addProperty("lineup_applied", result.lineupApplied());
                    body.addProperty("battle_config_applied", false);
                    body.addProperty("scope", effectiveBuildsOnly ? "builds-only" : "strict-builds");
                    if (effectiveBuildsOnly) {
                        JsonArray excluded = new JsonArray();
                        excluded.add("battle_config"); excluded.add("avatars.*.techniques");
                        excluded.add("avatars.*.sp_value"); excluded.add("avatars.*.sp_max");
                        body.add("excluded_fields", excluded);
                    }
                    ctx.status(200); ctx.contentType("application/json"); ctx.result(body.toString());
                }
            }
        } catch (UnsupportedOperationException e) {
            response(ctx, 422, e.getMessage());
        } catch (JsonParseException | IllegalArgumentException | IllegalStateException e) {
            response(ctx, 400, "Invalid SRTools request: " + safeMessage(e));
        } catch (Exception e) {
            // Never log credentials, request bodies, or exception messages containing input.
            LunarCore.getLogger().warn("SRTools request failed ({})", e.getClass().getSimpleName());
            response(ctx, 500, "SRTools operation failed. If import began, its pre-import backup was retained.");
        } finally { if (acquired) SLOTS.release(); }
    }

    public static boolean isRemoteAllowed() {
        String env = System.getenv("BASSAPS_SRTOOLS_ALLOW_REMOTE");
        if (env != null && !env.isBlank()) {
            return "true".equalsIgnoreCase(env.trim()) || "1".equals(env.trim());
        }
        return LunarCore.getConfig() != null
                && LunarCore.getConfig().getSrTools() != null
                && LunarCore.getConfig().getSrTools().isAllowRemote();
    }

    private static boolean isValidUsernameToken(String username) {
        if (username.equals(".") || username.equals("..")) return false;
        for (int i = 0; i < username.length(); i++) {
            char c = username.charAt(i);
            if (c <= 0x20 || c == 0x7F || c == '/' || c == '\\') return false;
        }
        return true;
    }

    private static String safeMessage(Exception error) {
        // Gson parse diagnostics can quote input, including a password field.
        return error instanceof JsonParseException || error instanceof IllegalStateException
                ? "Malformed JSON structure" : error.getMessage();
    }

    private static void response(Context ctx, int status, String message) {
        JsonObject body = new JsonObject(); body.addProperty("status", status); body.addProperty("message", message);
        String path = ctx.path();
        body.addProperty("scope", path.equals("/builds-only") || path.startsWith("/builds-only/") ? "builds-only" : "strict-builds");
        ctx.status(status); ctx.contentType("application/json"); ctx.result(body.toString());
    }
}
