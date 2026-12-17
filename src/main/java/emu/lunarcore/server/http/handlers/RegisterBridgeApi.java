package emu.lunarcore.server.http.handlers;

import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import emu.lunarcore.Config.RegisterBridgeOptions;
import emu.lunarcore.LunarCore;
import emu.lunarcore.game.account.Account;
import emu.lunarcore.game.account.AccountHelper;
import emu.lunarcore.game.player.Player;
import io.javalin.Javalin;
import io.javalin.http.ContentType;
import io.javalin.http.Context;

/**
 * M7H-compatible account registration and player session bridge for https://register.bassaps.com/register
 * and BassaPS Launcher auth.
 *
 * Implements the exact wire contracts expected by bassaps-register:
 * - POST /account/register (server/m7h-public-registration.ts)
 * - POST /player/login, /player/session, /player/logout (server/m7h-player.ts)
 *
 * Security:
 * - When BASSAPS_BRIDGE_SECRET (env) or config.registerBridge.bridgeSecret is configured,
 *   every request must provide a matching X-Bassaps-Bridge-Secret header (constant-time check).
 * - When no bridge secret is configured, only loopback clients (127.0.0.1 / ::1) are allowed
 *   when allowLoopbackWithoutSecret is true; non-loopback requests fail closed with HTTP 403.
 * - Never logs passwords, emails, bridge secrets, or session tokens.
 */
public final class RegisterBridgeApi {
    public static final String LAUNCHER_TOKEN_HEADER = "X-Bassaps-Launcher-Token";
    public static final String DEFAULT_LAUNCHER_AUTH_VERIFY_URL = "https://register.bassaps.com/api/launcher/me";
    private static final int MAX_BODY_BYTES = 16 * 1024;
    private static final long SESSION_TTL_MS = 24L * 60L * 60L * 1000L;
    private static final long ADMIN_SESSION_TTL_MS = 5L * 60L * 1000L;
    private static final int MAX_SESSIONS = 4096;
    private static final int MAX_ADMIN_SESSIONS = 64;
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z0-9_.-]{3,32}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern NUMERIC_UID_PATTERN = Pattern.compile("^[1-9][0-9]{0,9}$");
    private static final Pattern HEX64_TOKEN_PATTERN = Pattern.compile("^[a-f0-9]{64}$");

    private static final Object REGISTRATION_LOCK = new Object();
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Map<String, PlayerSession> SESSIONS = new ConcurrentHashMap<>();
    private static final Map<String, Long> ADMIN_SESSIONS = new ConcurrentHashMap<>();
    private static final HttpClient VERIFY_HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    private record PlayerSession(int uid, String role, long expiresAtMs) {}
    public record LauncherAuthResult(boolean valid, int uid, String reason) {}

    private RegisterBridgeApi() {}

    public static void register(Javalin app) {
        app.post("/account/register", RegisterBridgeApi::handleRegister);
        app.post("/player/login", RegisterBridgeApi::handlePlayerLogin);
        app.post("/player/session", RegisterBridgeApi::handlePlayerSession);
        app.post("/player/logout", RegisterBridgeApi::handlePlayerLogout);
        app.post("/portal/account/login", RegisterBridgeApi::handlePortalAccountLogin);
        app.post("/portal/account/profile", RegisterBridgeApi::handlePortalAccountProfile);
        app.post("/admin/api/login", RegisterBridgeApi::handleAdminApiLogin);
        app.get("/admin/api/accounts", RegisterBridgeApi::handleAdminApiAccounts);
        app.post("/admin/api/logout", RegisterBridgeApi::handleAdminApiLogout);
    }

    public static String resolveExpectedBridgeSecret() {
        String env = System.getenv("BASSAPS_BRIDGE_SECRET");
        if (env != null && !env.isBlank()) {
            return env.trim();
        }
        RegisterBridgeOptions opts = getOptions();
        if (opts.getBridgeSecret() != null && !opts.getBridgeSecret().isBlank()) {
            return opts.getBridgeSecret().trim();
        }
        return "";
    }

    public static boolean isAuthorizedBridgeRequest(String remoteAddr, String suppliedSecret, RegisterBridgeOptions opts) {
        String expected = resolveExpectedBridgeSecret();
        if (!expected.isEmpty()) {
            if (suppliedSecret == null || suppliedSecret.isEmpty()) {
                return false;
            }
            return MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8),
                    suppliedSecret.getBytes(StandardCharsets.UTF_8));
        }
        if (opts == null || !opts.isAllowLoopbackWithoutSecret()) {
            return false;
        }
        return isLoopback(remoteAddr);
    }

    private static boolean isLoopback(String remoteAddr) {
        if (remoteAddr == null || remoteAddr.isBlank()) {
            return false;
        }
        try {
            return InetAddress.getByName(remoteAddr).isLoopbackAddress();
        } catch (Exception e) {
            return false;
        }
    }

    private static RegisterBridgeOptions getOptions() {
        if (LunarCore.getConfig() != null && LunarCore.getConfig().getRegisterBridge() != null) {
            return LunarCore.getConfig().getRegisterBridge();
        }
        return new RegisterBridgeOptions();
    }

    private static void applySecurityHeaders(Context ctx) {
        ctx.header("Cache-Control", "no-store");
        ctx.header("X-Content-Type-Options", "nosniff");
        ctx.contentType(ContentType.APPLICATION_JSON);
    }

    private static JsonObject readBoundedJson(Context ctx) {
        try {
            if (ctx.req().getContentLengthLong() > MAX_BODY_BYTES) {
                return null;
            }
            byte[] raw = ctx.req().getInputStream().readNBytes(MAX_BODY_BYTES + 1);
            if (raw.length > MAX_BODY_BYTES) {
                return null;
            }
            if (raw.length == 0) {
                return new JsonObject();
            }
            var elem = JsonParser.parseString(new String(raw, StandardCharsets.UTF_8));
            return elem != null && elem.isJsonObject() ? elem.getAsJsonObject() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String getString(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) {
            return "";
        }
        try {
            return obj.get(key).isJsonPrimitive() ? obj.get(key).getAsString() : "";
        } catch (Exception e) {
            return "";
        }
    }

    private static void sendJson(Context ctx, int status, JsonObject body) {
        applySecurityHeaders(ctx);
        ctx.status(status);
        ctx.result(body.toString());
    }

    private static void sendRejection(Context ctx, int status, int retcode, String message) {
        JsonObject res = new JsonObject();
        res.addProperty("retcode", retcode);
        res.addProperty("message", message);
        sendJson(ctx, status, res);
    }

    public static String validateRegistrationFields(
            String username,
            String email,
            String password,
            String confirmPassword,
            String deviceId,
            boolean requireDeviceId) {
        String u = username == null ? "" : username.trim();
        if (u.isEmpty()) {
            return "Username cannot be empty";
        }
        if (!USERNAME_PATTERN.matcher(u).matches()) {
            return "Username must be 3-32 characters of A-Z, 0-9, _ . -";
        }
        String e = email == null ? "" : email.trim();
        if (e.isEmpty()) {
            return "Email cannot be empty";
        }
        if (e.length() > 320) {
            return "Email is too long";
        }
        if (!EMAIL_PATTERN.matcher(e).matches()) {
            return "Email is invalid";
        }
        if (password == null || password.isEmpty()) {
            return "Password cannot be empty";
        }
        if (password.length() > 128) {
            return "Password is too long";
        }
        if (password.length() < 8) {
            return "Password cannot be empty";
        }
        if (!password.equals(confirmPassword)) {
            return "Passwords do not match";
        }
        if (requireDeviceId && (deviceId == null || deviceId.trim().isEmpty())) {
            return "Registration requires a device ID";
        }
        return null;
    }

    private static void handleRegister(Context ctx) {
        RegisterBridgeOptions opts = getOptions();
        if (!isAuthorizedBridgeRequest(ctx.req().getRemoteAddr(), ctx.header("X-Bassaps-Bridge-Secret"), opts)) {
            sendRejection(ctx, 403, -1, "Forbidden");
            return;
        }
        if (!opts.isEnabled()) {
            sendRejection(ctx, 200, -1, "Registration is disabled");
            return;
        }
        JsonObject req = readBoundedJson(ctx);
        if (req == null) {
            sendRejection(ctx, 400, -1, "Invalid request");
            return;
        }

        String username = getString(req, "username").trim();
        String email = getString(req, "email").trim().toLowerCase(Locale.ROOT);
        String password = getString(req, "password");
        String confirmPassword = getString(req, "confirm_password");
        String deviceId = getString(req, "device_id").trim();

        String validationError = validateRegistrationFields(
                username, email, password, confirmPassword, deviceId, opts.isRequireDeviceId());
        if (validationError != null) {
            sendRejection(ctx, 200, -1, validationError);
            return;
        }

        Account created;
        int playerUid;
        synchronized (REGISTRATION_LOCK) {
            if (AccountHelper.existsByUsernameIgnoreCase(username)) {
                sendRejection(ctx, 200, -1, "Username already exists");
                return;
            }
            if (AccountHelper.existsByEmailIgnoreCase(email)) {
                sendRejection(ctx, 200, -1, "Email already exists");
                return;
            }
            playerUid = allocatePlayerUid();
            created = AccountHelper.createRegisteredAccount(username, email, password, playerUid);
            if (created == null) {
                sendRejection(ctx, 200, -1, "Username already exists");
                return;
            }
        }

        LunarCore.getLogger().info("[RegisterBridge] Created account uid={} via register bridge", playerUid);

        String uidStr = Integer.toString(playerUid);
        JsonObject accountObj = new JsonObject();
        accountObj.addProperty("uid", uidStr);
        JsonObject userInfoObj = new JsonObject();
        userInfoObj.addProperty("aid", uidStr);

        JsonObject data = new JsonObject();
        data.add("account", accountObj);
        data.add("user_info", userInfoObj);
        data.addProperty("email_verification_required", false);
        data.addProperty("email_sent", false);

        JsonObject res = new JsonObject();
        res.addProperty("retcode", 0);
        res.addProperty("message", "OK");
        res.add("data", data);
        sendJson(ctx, 200, res);
    }

    private static int allocatePlayerUid() {
        var gameDb = LunarCore.getGameDatabase();
        var accountDb = LunarCore.getAccountDatabase();
        for (int attempt = 0; attempt < 10_000; attempt++) {
            int candidate = gameDb.getNextObjectId(Player.class);
            if (candidate <= 0) {
                continue;
            }
            if (!gameDb.checkIfObjectExists(Player.class, candidate)
                    && accountDb.getObjectByField(Account.class, "reservedPlayerUid", candidate) == null) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not allocate a unique player UID");
    }

    private static void handlePlayerLogin(Context ctx) {
        RegisterBridgeOptions opts = getOptions();
        if (!isAuthorizedBridgeRequest(ctx.req().getRemoteAddr(), ctx.header("X-Bassaps-Bridge-Secret"), opts)) {
            sendRejection(ctx, 403, -1, "Forbidden");
            return;
        }
        if (!opts.isEnabled()) {
            sendRejection(ctx, 403, -1, "Bridge disabled");
            return;
        }
        JsonObject req = readBoundedJson(ctx);
        if (req == null) {
            sendRejection(ctx, 400, -1, "Invalid request");
            return;
        }
        String identifier = getString(req, "username").trim();
        String password = getString(req, "password");
        AuthenticatedAccount auth = authenticateAccount(identifier, password);
        if (auth == null) {
            sendRejection(ctx, 401, -1, "Invalid credentials");
            return;
        }

        pruneExpiredSessions();
        String token = generateSessionToken();
        SESSIONS.put(token, new PlayerSession(auth.uid(), "user", System.currentTimeMillis() + SESSION_TTL_MS));

        JsonObject playerObj = new JsonObject();
        playerObj.addProperty("uid", auth.uid());
        playerObj.addProperty("role", "user");

        JsonObject data = new JsonObject();
        data.addProperty("token", token);
        data.add("player", playerObj);

        JsonObject res = new JsonObject();
        res.addProperty("retcode", 0);
        res.addProperty("message", "OK");
        res.add("data", data);
        sendJson(ctx, 200, res);
    }

    private record AuthenticatedAccount(Account account, int uid) {}

    private static AuthenticatedAccount authenticateAccount(String identifier, String password) {
        if (identifier == null || identifier.isEmpty() || password == null || password.isEmpty() || password.length() > 128) {
            return null;
        }

        Account account = null;
        int resolvedUid = 0;
        if (NUMERIC_UID_PATTERN.matcher(identifier).matches()) {
            int parsedUid = Integer.parseInt(identifier);
            Player player = LunarCore.getGameDatabase().getObjectByUid(Player.class, parsedUid);
            if (player != null && player.getAccountUid() != null) {
                account = LunarCore.getAccountDatabase().getObjectByField(Account.class, "_id", player.getAccountUid());
                resolvedUid = player.getUid();
            }
            if (account == null) {
                account = LunarCore.getAccountDatabase().getObjectByField(Account.class, "reservedPlayerUid", parsedUid);
                if (account != null) {
                    resolvedUid = parsedUid;
                }
            }
        }
        if (account == null) {
            account = AccountHelper.findByUsernameOrEmail(identifier);
            if (account != null) {
                Player player = LunarCore.getGameDatabase().getObjectByField(Player.class, "accountUid", account.getUid());
                if (player != null) {
                    resolvedUid = player.getUid();
                } else if (account.getReservedPlayerUid() > 0) {
                    resolvedUid = account.getReservedPlayerUid();
                }
            }
        }

        if (account == null || resolvedUid <= 0 || !account.hasPassword() || !account.verifyPassword(password)) {
            return null;
        }
        return new AuthenticatedAccount(account, resolvedUid);
    }

    public static boolean isPortalAdminUid(int uid, RegisterBridgeOptions opts) {
        if (uid <= 0) {
            return false;
        }
        String env = System.getenv("BASSAPS_WEB_ADMIN_UIDS");
        if (env != null && !env.isBlank()) {
            for (String part : env.split(",")) {
                String trimmed = part.trim();
                if (NUMERIC_UID_PATTERN.matcher(trimmed).matches() && Integer.parseInt(trimmed) == uid) {
                    return true;
                }
            }
        }
        if (opts != null && opts.getAdminUids() != null) {
            for (Integer adminUid : opts.getAdminUids()) {
                if (adminUid != null && adminUid == uid) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String resolvePortalDisplayName(int uid, Account account) {
        String name = account != null && account.getUsername() != null ? account.getUsername().trim() : "";
        if (name.isEmpty()) {
            var gameDb = LunarCore.getGameDatabase();
            if (gameDb != null) {
                Player player = gameDb.getObjectByUid(Player.class, uid);
                if (player != null && player.getName() != null && !player.getName().isBlank()) {
                    name = player.getName().trim();
                }
            }
        }
        if (name.isEmpty()) {
            name = "UID " + uid;
        }
        if (name.length() > 128) {
            name = name.substring(0, 128);
        }
        return name;
    }

    private static JsonObject buildPortalProfileJson(int uid, Account account, RegisterBridgeOptions opts) {
        JsonObject userObj = new JsonObject();
        userObj.addProperty("uid", Integer.toString(uid));
        userObj.addProperty("name", resolvePortalDisplayName(uid, account));
        userObj.addProperty("admin", isPortalAdminUid(uid, opts));
        return userObj;
    }

    private static void handlePortalAccountLogin(Context ctx) {
        RegisterBridgeOptions opts = getOptions();
        if (!isAuthorizedBridgeRequest(ctx.req().getRemoteAddr(), ctx.header("X-Bassaps-Bridge-Secret"), opts)) {
            sendRejection(ctx, 403, -1, "Forbidden");
            return;
        }
        if (!opts.isEnabled()) {
            sendRejection(ctx, 403, -1, "Bridge disabled");
            return;
        }
        JsonObject req = readBoundedJson(ctx);
        if (req == null) {
            sendRejection(ctx, 400, -1, "Invalid request");
            return;
        }
        String identifier = getString(req, "login").trim();
        if (identifier.isEmpty()) {
            identifier = getString(req, "username").trim();
        }
        String password = getString(req, "password");
        AuthenticatedAccount auth = authenticateAccount(identifier, password);
        if (auth == null) {
            sendRejection(ctx, 401, -1, "Invalid credentials");
            return;
        }

        pruneExpiredSessions();
        String token = generateSessionToken();
        SESSIONS.put(token, new PlayerSession(auth.uid(), "user", System.currentTimeMillis() + SESSION_TTL_MS));

        JsonObject data = new JsonObject();
        data.addProperty("token", token);
        data.add("user", buildPortalProfileJson(auth.uid(), auth.account(), opts));

        JsonObject res = new JsonObject();
        res.addProperty("retcode", 0);
        res.addProperty("message", "OK");
        res.add("data", data);
        sendJson(ctx, 200, res);
    }

    private static void handlePortalAccountProfile(Context ctx) {
        RegisterBridgeOptions opts = getOptions();
        if (!isAuthorizedBridgeRequest(ctx.req().getRemoteAddr(), ctx.header("X-Bassaps-Bridge-Secret"), opts)) {
            sendRejection(ctx, 403, -1, "Forbidden");
            return;
        }
        String token = extractBearerToken(ctx.header("Authorization"));
        PlayerSession session = token == null ? null : SESSIONS.get(token);
        if (session == null || session.expiresAtMs() <= System.currentTimeMillis()) {
            if (token != null) {
                SESSIONS.remove(token);
            }
            sendRejection(ctx, 401, -1, "Invalid session");
            return;
        }
        Account account = findAccountByGameUid(session.uid());
        if (account == null) {
            SESSIONS.remove(token);
            sendRejection(ctx, 401, -1, "Invalid session");
            return;
        }

        JsonObject res = new JsonObject();
        res.addProperty("retcode", 0);
        res.addProperty("message", "OK");
        res.add("data", buildPortalProfileJson(session.uid(), account, opts));
        sendJson(ctx, 200, res);
    }

    public static String resolveExpectedAdminApiKey(RegisterBridgeOptions opts) {
        String env = System.getenv("BASSAPS_ADMIN_API_KEY");
        if (env != null && !env.isBlank()) {
            return env.trim();
        }
        if (opts != null && opts.getAdminApiKey() != null && !opts.getAdminApiKey().isBlank()) {
            return opts.getAdminApiKey().trim();
        }
        return "";
    }

    public static boolean isValidAdminApiKey(String supplied, RegisterBridgeOptions opts) {
        String expected = resolveExpectedAdminApiKey(opts);
        if (expected.isEmpty() || supplied == null || supplied.isEmpty()) {
            return false;
        }
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                supplied.getBytes(StandardCharsets.UTF_8));
    }

    private static void handleAdminApiLogin(Context ctx) {
        RegisterBridgeOptions opts = getOptions();
        if (!opts.isEnabled() || !isLoopback(ctx.req().getRemoteAddr())) {
            sendRejection(ctx, 403, -1, "Forbidden");
            return;
        }
        JsonObject req = readBoundedJson(ctx);
        if (req == null) {
            sendRejection(ctx, 400, -1, "Invalid request");
            return;
        }
        String suppliedKey = getString(req, "admin_key").trim();
        if (!isValidAdminApiKey(suppliedKey, opts)) {
            sendRejection(ctx, 401, -1, "Invalid admin key");
            return;
        }
        pruneExpiredAdminSessions();
        String token = generateSessionToken();
        ADMIN_SESSIONS.put(token, System.currentTimeMillis() + ADMIN_SESSION_TTL_MS);

        JsonObject data = new JsonObject();
        data.addProperty("token", token);
        JsonObject res = new JsonObject();
        res.addProperty("retcode", 0);
        res.addProperty("message", "OK");
        res.add("data", data);
        sendJson(ctx, 200, res);
    }

    private static void handleAdminApiAccounts(Context ctx) {
        RegisterBridgeOptions opts = getOptions();
        if (!opts.isEnabled() || !isLoopback(ctx.req().getRemoteAddr())) {
            sendRejection(ctx, 403, -1, "Forbidden");
            return;
        }
        String token = extractBearerToken(ctx.header("Authorization"));
        Long expires = token == null ? null : ADMIN_SESSIONS.get(token);
        if (expires == null || expires <= System.currentTimeMillis()) {
            if (token != null) {
                ADMIN_SESSIONS.remove(token);
            }
            sendRejection(ctx, 401, -1, "Unauthorized");
            return;
        }

        com.google.gson.JsonArray accountsArr = new com.google.gson.JsonArray();
        var accountDb = LunarCore.getAccountDatabase();
        var gameDb = LunarCore.getGameDatabase();
        if (accountDb != null) {
            accountDb.getObjects(Account.class).forEach(acc -> {
                if (acc == null) {
                    return;
                }
                int uid = 0;
                if (gameDb != null && acc.getUid() != null) {
                    Player player = gameDb.getObjectByField(Player.class, "accountUid", acc.getUid());
                    if (player != null && player.getUid() > 0) {
                        uid = player.getUid();
                    }
                }
                if (uid <= 0 && acc.getReservedPlayerUid() > 0) {
                    uid = acc.getReservedPlayerUid();
                }
                if (uid <= 0) {
                    return;
                }
                JsonObject entry = new JsonObject();
                entry.addProperty("uid", uid);
                entry.addProperty("username", acc.getUsername() != null ? acc.getUsername() : "");
                entry.addProperty("email", acc.getRegisteredEmail() != null ? acc.getRegisteredEmail() : "");
                accountsArr.add(entry);
            });
        }

        JsonObject data = new JsonObject();
        data.add("accounts", accountsArr);
        JsonObject res = new JsonObject();
        res.addProperty("retcode", 0);
        res.addProperty("message", "OK");
        res.add("data", data);
        sendJson(ctx, 200, res);
    }

    private static void handleAdminApiLogout(Context ctx) {
        if (!isLoopback(ctx.req().getRemoteAddr())) {
            sendRejection(ctx, 403, -1, "Forbidden");
            return;
        }
        String token = extractBearerToken(ctx.header("Authorization"));
        if (token != null) {
            ADMIN_SESSIONS.remove(token);
        }
        JsonObject data = new JsonObject();
        data.addProperty("ok", true);
        JsonObject res = new JsonObject();
        res.addProperty("retcode", 0);
        res.addProperty("message", "OK");
        res.add("data", data);
        sendJson(ctx, 200, res);
    }

    private static void pruneExpiredAdminSessions() {
        long now = System.currentTimeMillis();
        ADMIN_SESSIONS.entrySet().removeIf(e -> e.getValue() <= now);
        if (ADMIN_SESSIONS.size() >= MAX_ADMIN_SESSIONS) {
            ADMIN_SESSIONS.clear();
        }
    }

    private static void handlePlayerSession(Context ctx) {
        RegisterBridgeOptions opts = getOptions();
        if (!isAuthorizedBridgeRequest(ctx.req().getRemoteAddr(), ctx.header("X-Bassaps-Bridge-Secret"), opts)) {
            sendRejection(ctx, 403, -1, "Forbidden");
            return;
        }
        String token = extractBearerToken(ctx.header("Authorization"));
        PlayerSession session = token == null ? null : SESSIONS.get(token);
        if (session == null || session.expiresAtMs() <= System.currentTimeMillis()) {
            if (token != null) {
                SESSIONS.remove(token);
            }
            sendRejection(ctx, 401, -1, "Invalid session");
            return;
        }
        JsonObject data = new JsonObject();
        data.addProperty("uid", session.uid());
        data.addProperty("role", session.role());

        JsonObject res = new JsonObject();
        res.addProperty("retcode", 0);
        res.addProperty("message", "OK");
        res.add("data", data);
        sendJson(ctx, 200, res);
    }

    private static void handlePlayerLogout(Context ctx) {
        RegisterBridgeOptions opts = getOptions();
        if (!isAuthorizedBridgeRequest(ctx.req().getRemoteAddr(), ctx.header("X-Bassaps-Bridge-Secret"), opts)) {
            sendRejection(ctx, 403, -1, "Forbidden");
            return;
        }
        String token = extractBearerToken(ctx.header("Authorization"));
        if (token != null) {
            SESSIONS.remove(token);
        }
        JsonObject data = new JsonObject();
        data.addProperty("ok", true);

        JsonObject res = new JsonObject();
        res.addProperty("retcode", 0);
        res.addProperty("message", "OK");
        res.add("data", data);
        sendJson(ctx, 200, res);
    }

    private static String extractBearerToken(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return null;
        }
        String token = authHeader.substring(7).trim();
        return token.isEmpty() ? null : token;
    }

    private static String generateSessionToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private static void pruneExpiredSessions() {
        long now = System.currentTimeMillis();
        SESSIONS.entrySet().removeIf(e -> e.getValue().expiresAtMs() <= now);
        if (SESSIONS.size() >= MAX_SESSIONS) {
            SESSIONS.clear();
        }
    }

    public static boolean isValidLauncherTokenFormat(String token) {
        return token != null && HEX64_TOKEN_PATTERN.matcher(token.trim()).matches();
    }

    public static URI resolveLauncherVerifyUri(RegisterBridgeOptions opts) {
        String raw = System.getenv("BASSAPS_LAUNCHER_AUTH_VERIFY_URL");
        if (raw == null || raw.isBlank()) {
            raw = opts != null ? opts.getLauncherAuthVerifyUrl() : null;
        }
        if (raw == null || raw.isBlank()) {
            raw = DEFAULT_LAUNCHER_AUTH_VERIFY_URL;
        }
        try {
            URI uri = URI.create(raw.trim());
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            if (host.isEmpty() || uri.getUserInfo() != null) {
                return null;
            }
            boolean loopback = "localhost".equals(host) || "127.0.0.1".equals(host) || "::1".equals(host) || "[::1]".equals(host);
            if ("https".equals(scheme) || ("http".equals(scheme) && loopback)) {
                return uri;
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    public static LauncherAuthResult verifyLauncherToken(String rawToken) {
        return verifyLauncherToken(rawToken, getOptions());
    }

    public static LauncherAuthResult verifyLauncherToken(String rawToken, RegisterBridgeOptions opts) {
        if (rawToken == null || rawToken.isBlank()) {
            return new LauncherAuthResult(false, 0, "missing_token");
        }
        String token = rawToken.trim();
        if (!isValidLauncherTokenFormat(token)) {
            return new LauncherAuthResult(false, 0, "invalid_token_format");
        }

        // Fast path: locally issued /player/login session token
        PlayerSession local = SESSIONS.get(token);
        if (local != null) {
            if (local.expiresAtMs() > System.currentTimeMillis() && local.uid() > 0) {
                return new LauncherAuthResult(true, local.uid(), "ok_local");
            }
            SESSIONS.remove(token);
        }

        URI verifyUri = resolveLauncherVerifyUri(opts);
        if (verifyUri == null) {
            return new LauncherAuthResult(false, 0, "verify_url_invalid");
        }

        try {
            HttpRequest request = HttpRequest.newBuilder(verifyUri)
                    .timeout(Duration.ofSeconds(5))
                    .header("Authorization", "Bearer " + token)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<InputStream> response = VERIFY_HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofInputStream());
            int status = response.statusCode();
            byte[] bodyBytes;
            try (InputStream in = response.body()) {
                bodyBytes = in.readNBytes(MAX_BODY_BYTES + 1);
            }
            if (status == 401 || status == 403) {
                return new LauncherAuthResult(false, 0, "unauthorized");
            }
            if (status != 200) {
                return new LauncherAuthResult(false, 0, "verify_http_" + status);
            }
            if (bodyBytes.length == 0 || bodyBytes.length > MAX_BODY_BYTES) {
                return new LauncherAuthResult(false, 0, "verify_body_invalid");
            }
            var parsed = JsonParser.parseString(new String(bodyBytes, StandardCharsets.UTF_8));
            if (parsed == null || !parsed.isJsonObject()) {
                return new LauncherAuthResult(false, 0, "verify_json_invalid");
            }
            JsonObject root = parsed.getAsJsonObject();
            if (!root.has("user") || !root.get("user").isJsonObject()) {
                return new LauncherAuthResult(false, 0, "verify_user_missing");
            }
            JsonObject user = root.getAsJsonObject("user");
            String idText = getString(user, "id").trim();
            if (!NUMERIC_UID_PATTERN.matcher(idText).matches()) {
                return new LauncherAuthResult(false, 0, "verify_uid_invalid");
            }
            int uid = Integer.parseInt(idText);
            return new LauncherAuthResult(true, uid, "ok_remote");
        } catch (Exception e) {
            return new LauncherAuthResult(false, 0, "verify_request_failed");
        }
    }

    public static Account findAccountByGameUid(int gameUid) {
        if (gameUid <= 0) {
            return null;
        }
        var gameDb = LunarCore.getGameDatabase();
        var accountDb = LunarCore.getAccountDatabase();
        if (gameDb != null && accountDb != null) {
            Player player = gameDb.getObjectByUid(Player.class, gameUid);
            if (player != null && player.getAccountUid() != null) {
                Account byPlayer = accountDb.getObjectByField(Account.class, "_id", player.getAccountUid());
                if (byPlayer != null) {
                    return byPlayer;
                }
            }
        }
        if (accountDb != null) {
            Account byReserved = accountDb.getObjectByField(Account.class, "reservedPlayerUid", gameUid);
            if (byReserved != null) {
                return byReserved;
            }
            return accountDb.getObjectByField(Account.class, "_id", Integer.toString(gameUid));
        }
        return null;
    }
}
