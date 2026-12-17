package emu.lunarcore.server.game;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import emu.lunarcore.GameConstants;
import emu.lunarcore.LunarCore;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.packet.SessionState;
import emu.lunarcore.server.packet.send.PacketClientDownloadDataScNotify;

/**
 * Server-driven XLua toolkit extensions built on top of ClientLuaService:
 *  1. FPS unlock (Application.targetFrameRate / vSyncCount)
 *  2. Speed / Slow-motion / Freeze (Time.timeScale, F7 hotkey)
 *  3. Free Camera (cloned camera + WASD/QE/Mouse/IJKL/ZX, F8 hotkey)
 *  4. FOV adjustment & close-up character dither disable (_UseDitherAlpha / _DitherAlpha)
 *  5. Realtime performance/coordinates HUD overlay
 *  6. In-game floating BASSAPS Quick Panel (F9 hotkey)
 *  7. Realtime server-wide announcement telop banner
 *  8. Field character scale modifier (mini / giant)
 *  9. Overworld fast dash / move speed boost
 * 10. Cinematic 21:9 letterbox bars (persists through F10 HideUI for screenshots/video)
 */
public final class ClientLuaToolkit {
    public static final int MIN_FPS = 30;
    public static final int MAX_FPS = 360;
    public static final double MIN_SPEED = 0.0;
    public static final double MAX_SPEED = 5.0;
    public static final double MIN_FOV = 15.0;
    public static final double MAX_FOV = 120.0;
    public static final double MIN_SCALE = 0.2;
    public static final double MAX_SCALE = 5.0;
    public static final double MIN_MOVE_SPEED = 1.0;
    public static final double MAX_MOVE_SPEED = 3.0;
    public static final double MIN_FREECAM_SPEED = 1.0;
    public static final double MAX_FREECAM_SPEED = 80.0;
    public static final int DEFAULT_ANNOUNCE_SECONDS = 8;
    public static final int MIN_ANNOUNCE_SECONDS = 1;
    public static final int MAX_ANNOUNCE_SECONDS = 60;
    public static final int GUIDE_IMAGE_CHUNK_CHARS = 10000;
    public static final int MAX_SAFE_SINGLE_PACKET_BYTES = 32768;
    public static final double INITIAL_SIGN_X = GameConstants.START_POS.getX() / 1000.0;
    public static final double INITIAL_SIGN_Y = (GameConstants.START_POS.getY() / 1000.0) + 2.30;
    public static final double INITIAL_SIGN_Z = (GameConstants.START_POS.getZ() / 1000.0) + 3.40;
    public static final double DEFAULT_SIGN_SCALE = 1.0;

    private static final String GUIDE_BOARD_FILE_NAME = "guide-board.jpg";
    private static final String GUIDE_BOARD_RESOURCE = "/bassaps-guide-board.jpg";
    private static final Set<GameSession> GUIDE_TEXTURE_SENT =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final ScheduledExecutorService SIGN_SYNC_EXECUTOR =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "ClientLua-GuideSignSync");
                t.setDaemon(true);
                return t;
            });
    private static volatile String cachedGuideBoardBase64;

    private ClientLuaToolkit() {
    }

    public static int clampFps(int fps) {
        if (fps <= 0) {
            return -1; // unlimited
        }
        return Math.max(MIN_FPS, Math.min(MAX_FPS, fps));
    }

    public static double clampSpeed(double speed) {
        if (Double.isNaN(speed) || Double.isInfinite(speed)) {
            return 1.0;
        }
        return Math.max(MIN_SPEED, Math.min(MAX_SPEED, speed));
    }

    public static double clampFov(double fov) {
        if (Double.isNaN(fov) || Double.isInfinite(fov)) {
            return 60.0;
        }
        return Math.max(MIN_FOV, Math.min(MAX_FOV, fov));
    }

    public static double clampScale(double scale) {
        if (Double.isNaN(scale) || Double.isInfinite(scale)) {
            return 1.0;
        }
        return Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale));
    }

    public static double clampMoveSpeed(double mult) {
        if (Double.isNaN(mult) || Double.isInfinite(mult)) {
            return 1.0;
        }
        return Math.max(MIN_MOVE_SPEED, Math.min(MAX_MOVE_SPEED, mult));
    }

    public static double clampFreecamSpeed(double speed) {
        if (Double.isNaN(speed) || Double.isInfinite(speed)) {
            return 8.0;
        }
        return Math.max(MIN_FREECAM_SPEED, Math.min(MAX_FREECAM_SPEED, speed));
    }

    public static int clampAnnounceSeconds(int seconds) {
        return Math.max(MIN_ANNOUNCE_SECONDS, Math.min(MAX_ANNOUNCE_SECONDS, seconds));
    }

    /** Strips leading/trailing indentation and standalone -- comment lines so KCP packets stay well below MTU/window limits. */
    public static String compactLua(String lua) {
        if (lua == null || lua.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(lua.length() / 2);
        String[] lines = lua.split("\n", -1);
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("--")) {
                continue;
            }
            sb.append(trimmed).append('\n');
        }
        return sb.toString();
    }

    private static void sendWithCore(GameSession session, String actionLua) {
        if (session == null) {
            return;
        }
        session.send(new PacketClientDownloadDataScNotify(compactLua(buildToolkitCoreLua())));
        session.send(new PacketClientDownloadDataScNotify(compactLua(buildToolkitUiLua())));
        session.send(new PacketClientDownloadDataScNotify(compactLua(ClientLuaService.buildFrameHookInstallerLua())));
        if (actionLua != null && !actionLua.isBlank()) {
            session.send(new PacketClientDownloadDataScNotify(compactLua(actionLua)));
        }
    }

    public static void sendFps(GameSession session, Integer fpsOrNullForReset) {
        String action = buildFpsActionLua(fpsOrNullForReset);
        sendWithCore(session, action);
    }

    public static void sendSpeed(GameSession session, Double speedOrNullForReset) {
        String action = buildSpeedActionLua(speedOrNullForReset);
        sendWithCore(session, action);
    }

    public static void sendFreecam(GameSession session, String mode, Double speedOverride) {
        String action = buildFreecamActionLua(mode, speedOverride);
        sendWithCore(session, action);
    }

    public static void sendFov(GameSession session, Double fovOrNullForReset) {
        String action = buildFovActionLua(fovOrNullForReset);
        sendWithCore(session, action);
    }

    public static void sendDither(GameSession session, String mode) {
        String action = buildDitherActionLua(mode);
        sendWithCore(session, action);
    }

    public static void sendPerfHud(GameSession session, String mode) {
        String action = buildPerfHudActionLua(mode);
        sendWithCore(session, action);
    }

    public static void sendPanel(GameSession session, String mode) {
        String action = buildPanelActionLua(mode);
        sendWithCore(session, action);
    }

    public static void sendScale(GameSession session, Double scaleOrNullForReset) {
        String action = buildScaleActionLua(scaleOrNullForReset);
        sendWithCore(session, action);
    }

    public static void sendMoveSpeed(GameSession session, Double multOrNullForReset) {
        String action = buildMoveSpeedActionLua(multOrNullForReset);
        sendWithCore(session, action);
    }

    public static void sendCinema(GameSession session, String mode, Double barFractionOverride) {
        String action = buildCinemaActionLua(mode, barFractionOverride);
        sendWithCore(session, action);
    }

    public static void sendResetAll(GameSession session) {
        sendWithCore(session, buildResetAllActionLua());
    }

    /** Loads data/guide-board.jpg (or .png) if present, falling back to bundled /bassaps-guide-board.jpg. */
    public static synchronized String getGuideBoardBase64(boolean forceReload) {
        if (!forceReload && cachedGuideBoardBase64 != null) {
            return cachedGuideBoardBase64;
        }
        byte[] bytes = loadGuideBoardBytes();
        if (bytes == null || bytes.length == 0) {
            return "";
        }
        cachedGuideBoardBase64 = Base64.getEncoder().encodeToString(bytes);
        return cachedGuideBoardBase64;
    }

    private static byte[] loadGuideBoardBytes() {
        try {
            String dataDir = (LunarCore.getConfig() != null && LunarCore.getConfig().getDataDir() != null)
                    ? LunarCore.getConfig().getDataDir()
                    : "./data";
            for (String candidate : new String[]{GUIDE_BOARD_FILE_NAME, "guide-board.png"}) {
                Path p = Path.of(dataDir).resolve(candidate);
                if (Files.isRegularFile(p) && Files.size(p) > 0 && Files.size(p) <= 2_000_000L) {
                    return Files.readAllBytes(p);
                }
            }
        } catch (IOException ignored) {
        }
        try (InputStream in = ClientLuaToolkit.class.getResourceAsStream(GUIDE_BOARD_RESOURCE)) {
            if (in != null) {
                return in.readAllBytes();
            }
        } catch (IOException ignored) {
        }
        return null;
    }

    public static List<String> buildGuideBoardChunkLuas(String base64) {
        List<String> chunks = new ArrayList<>();
        if (base64 == null || base64.isEmpty()) {
            return chunks;
        }
        chunks.add("pcall(function() _G.__BASSAPS_SIGN_CHUNKS = {} end)\n");
        int len = base64.length();
        int idx = 1;
        for (int pos = 0; pos < len; pos += GUIDE_IMAGE_CHUNK_CHARS) {
            int end = Math.min(len, pos + GUIDE_IMAGE_CHUNK_CHARS);
            String part = base64.substring(pos, end);
            chunks.add("pcall(function() local c = rawget(_G, \"__BASSAPS_SIGN_CHUNKS\"); if c == nil then c = {}; _G.__BASSAPS_SIGN_CHUNKS = c end; c["
                    + idx + "] = \"" + part + "\" end)\n");
            idx++;
        }
        chunks.add("pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.commitGuideTexture() end end)\n");
        return chunks;
    }

    public static void ensureGuideBoardTextureSent(GameSession session, boolean forceReload) {
        if (session == null) {
            return;
        }
        if (!forceReload && GUIDE_TEXTURE_SENT.contains(session)) {
            return;
        }
        String b64 = getGuideBoardBase64(forceReload);
        if (b64 == null || b64.isEmpty()) {
            return;
        }
        List<String> packets = buildGuideBoardChunkLuas(b64);
        for (String lua : packets) {
            session.send(new PacketClientDownloadDataScNotify(lua));
        }
        GUIDE_TEXTURE_SENT.add(session);
    }

    public static boolean isInitialSpawnScene(int planeId, int floorId) {
        return planeId == GameConstants.START_PLANE_ID && floorId == GameConstants.START_FLOOR_ID;
    }

    public static void syncGuideBoardForScene(GameSession session, int planeId, int floorId) {
        if (session == null || session.getState() != SessionState.ACTIVE) {
            return;
        }
        if (isInitialSpawnScene(planeId, floorId)) {
            sendGuideBoardInFront(session, DEFAULT_SIGN_SCALE, false);
        } else {
            sendWithCore(session, buildGuideBoardHideActionLua());
        }
    }

    public static void scheduleGuideBoardSyncForScene(GameSession session, int planeId, int floorId) {
        if (session == null) {
            return;
        }
        SIGN_SYNC_EXECUTOR.schedule(() -> {
            try {
                if (session.getState() == SessionState.ACTIVE && session.getPlayer() != null) {
                    Player p = session.getPlayer();
                    if (p.getPlaneId() == planeId && p.getFloorId() == floorId) {
                        syncGuideBoardForScene(session, planeId, floorId);
                    }
                }
            } catch (Exception e) {
                LunarCore.getLogger().warn("Failed to sync XLua guide board: {}", e.getMessage());
            }
        }, 1600L, TimeUnit.MILLISECONDS);
    }

    public static void sendGuideBoardAt(GameSession session, double x, double y, double z, double scale, boolean forceReload) {
        if (session == null) {
            return;
        }
        sendWithCore(session, "");
        ensureGuideBoardTextureSent(session, forceReload);
        session.send(new PacketClientDownloadDataScNotify(buildGuideBoardSpawnActionLua(x, y, z, scale)));
    }

    public static void sendGuideBoardInFront(GameSession session, double scale, boolean forceReload) {
        if (session == null) {
            return;
        }
        sendWithCore(session, "");
        ensureGuideBoardTextureSent(session, forceReload);
        session.send(new PacketClientDownloadDataScNotify(buildGuideBoardHereActionLua(scale)));
    }

    public static void sendGuideBoardScreen(GameSession session, String mode, boolean forceReload) {
        if (session == null) {
            return;
        }
        sendWithCore(session, "");
        ensureGuideBoardTextureSent(session, forceReload);
        session.send(new PacketClientDownloadDataScNotify(buildGuideBoardScreenActionLua(mode)));
    }

    public static void sendGuideBoardHide(GameSession session) {
        sendWithCore(session, buildGuideBoardHideActionLua());
    }

    public static String buildGuideBoardSpawnActionLua(double x, double y, double z, double scale) {
        double s = Math.max(0.3, Math.min(3.0, scale));
        return String.format(Locale.ROOT,
                "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.spawnGuideBoard(%.3f, %.3f, %.3f, %.2f) end end)\n",
                x, y, z, s);
    }

    public static String buildGuideBoardHereActionLua(double scale) {
        double s = Math.max(0.3, Math.min(3.0, scale));
        return String.format(Locale.ROOT,
                "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.spawnGuideBoardInFront(%.2f) end end)\n",
                s);
    }

    public static String buildGuideBoardScreenActionLua(String mode) {
        String norm = mode == null ? "toggle" : mode.trim().toLowerCase(Locale.ROOT);
        return switch (norm) {
            case "on", "open", "show", "true", "1" ->
                    "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setGuideScreen(true) end end)\n";
            case "off", "close", "hide", "false", "0" ->
                    "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setGuideScreen(false) end end)\n";
            default ->
                    "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setGuideScreen(not tk.state.guideScreenOpen) end end)\n";
        };
    }

    public static String buildGuideBoardHideActionLua() {
        return "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.hideGuideBoard() end end)\n";
    }

    public static void sendAnnouncement(GameSession session, String title, String message, int durationSeconds) {
        if (session == null) {
            return;
        }
        String action = buildAnnounceActionLua(title, message, durationSeconds);
        sendWithCore(session, action);
    }

    public static void sendAnnouncementClear(GameSession session) {
        if (session == null) {
            return;
        }
        sendWithCore(session, buildAnnounceClearActionLua());
    }

    /** Broadcasts an XLua top-screen announcement banner to all active online players. */
    public static int broadcastAnnouncement(String title, String message, int durationSeconds) {
        GameServer server = LunarCore.getGameServer();
        if (server == null) {
            return 0;
        }
        List<Player> online = server.getOnlinePlayers();
        String coreLua = compactLua(buildToolkitCoreLua());
        String uiLua = compactLua(buildToolkitUiLua());
        String hookLua = compactLua(ClientLuaService.buildFrameHookInstallerLua());
        String actionLua = compactLua(buildAnnounceActionLua(title, message, durationSeconds));
        int delivered = 0;
        for (Player player : online) {
            if (player == null) {
                continue;
            }
            GameSession session = player.getSession();
            if (session != null && session.getState() == SessionState.ACTIVE) {
                session.send(new PacketClientDownloadDataScNotify(coreLua));
                session.send(new PacketClientDownloadDataScNotify(uiLua));
                session.send(new PacketClientDownloadDataScNotify(hookLua));
                session.send(new PacketClientDownloadDataScNotify(actionLua));
                delivered++;
            }
        }
        return delivered;
    }

    public static int broadcastAnnouncementClear() {
        GameServer server = LunarCore.getGameServer();
        if (server == null) {
            return 0;
        }
        List<Player> online = server.getOnlinePlayers();
        String coreLua = compactLua(buildToolkitCoreLua());
        String uiLua = compactLua(buildToolkitUiLua());
        String actionLua = compactLua(buildAnnounceClearActionLua());
        int delivered = 0;
        for (Player player : online) {
            if (player == null) {
                continue;
            }
            GameSession session = player.getSession();
            if (session != null && session.getState() == SessionState.ACTIVE) {
                session.send(new PacketClientDownloadDataScNotify(coreLua));
                session.send(new PacketClientDownloadDataScNotify(uiLua));
                session.send(new PacketClientDownloadDataScNotify(actionLua));
                delivered++;
            }
        }
        return delivered;
    }

    public static String buildFpsActionLua(Integer fpsOrNullForReset) {
        if (fpsOrNullForReset == null) {
            return "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setFps(nil) end end)\n";
        }
        int clamped = clampFps(fpsOrNullForReset);
        return "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setFps(" + clamped + ") end end)\n";
    }

    public static String buildSpeedActionLua(Double speedOrNullForReset) {
        if (speedOrNullForReset == null) {
            return "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setSpeed(nil) end end)\n";
        }
        String num = String.format(Locale.ROOT, "%.3f", clampSpeed(speedOrNullForReset));
        return "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setSpeed(" + num + ") end end)\n";
    }

    public static String buildFreecamActionLua(String mode, Double speedOverride) {
        StringBuilder sb = new StringBuilder();
        sb.append("pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk == nil then return end; ");
        if (speedOverride != null) {
            sb.append("tk.setFreecamSpeed(")
              .append(String.format(Locale.ROOT, "%.2f", clampFreecamSpeed(speedOverride)))
              .append("); ");
        }
        String norm = mode == null ? "toggle" : mode.trim().toLowerCase(Locale.ROOT);
        switch (norm) {
            case "on", "true", "1" -> sb.append("tk.setFreecam(true)");
            case "off", "false", "0", "reset" -> sb.append("tk.setFreecam(false)");
            case "speed" -> { /* speed only */ }
            default -> sb.append("tk.toggleFreecam()");
        }
        sb.append(" end)\n");
        return sb.toString();
    }

    public static String buildFovActionLua(Double fovOrNullForReset) {
        if (fovOrNullForReset == null) {
            return "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setFov(nil) end end)\n";
        }
        String num = String.format(Locale.ROOT, "%.2f", clampFov(fovOrNullForReset));
        return "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setFov(" + num + ") end end)\n";
    }

    public static String buildDitherActionLua(String mode) {
        String norm = mode == null ? "toggle" : mode.trim().toLowerCase(Locale.ROOT);
        return switch (norm) {
            case "off", "disable", "nodither", "closeup", "true", "1" ->
                    "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setDitherDisabled(true) end end)\n";
            case "on", "enable", "normal", "false", "0", "reset" ->
                    "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setDitherDisabled(false) end end)\n";
            default ->
                    "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setDitherDisabled(not tk.state.ditherOff) end end)\n";
        };
    }

    public static String buildPerfHudActionLua(String mode) {
        String norm = mode == null ? "toggle" : mode.trim().toLowerCase(Locale.ROOT);
        return switch (norm) {
            case "on", "show", "true", "1" ->
                    "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setPerfHud(true) end end)\n";
            case "off", "hide", "false", "0", "reset" ->
                    "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setPerfHud(false) end end)\n";
            default ->
                    "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setPerfHud(not tk.state.perfHud) end end)\n";
        };
    }

    public static String buildPanelActionLua(String mode) {
        String norm = mode == null ? "toggle" : mode.trim().toLowerCase(Locale.ROOT);
        return switch (norm) {
            case "on", "open", "show", "true", "1" ->
                    "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setPanel(true) end end)\n";
            case "off", "close", "hide", "false", "0" ->
                    "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setPanel(false) end end)\n";
            case "reset" ->
                    buildResetAllActionLua();
            default ->
                    "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setPanel(not tk.state.panelOpen) end end)\n";
        };
    }

    public static String buildScaleActionLua(Double scaleOrNullForReset) {
        if (scaleOrNullForReset == null) {
            return "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setScale(nil) end end)\n";
        }
        String num = String.format(Locale.ROOT, "%.2f", clampScale(scaleOrNullForReset));
        return "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setScale(" + num + ") end end)\n";
    }

    public static String buildMoveSpeedActionLua(Double multOrNullForReset) {
        if (multOrNullForReset == null) {
            return "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setMoveSpeed(nil) end end)\n";
        }
        String num = String.format(Locale.ROOT, "%.2f", clampMoveSpeed(multOrNullForReset));
        return "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setMoveSpeed(" + num + ") end end)\n";
    }

    public static String buildCinemaActionLua(String mode, Double barFractionOverride) {
        String norm = mode == null ? "toggle" : mode.trim().toLowerCase(Locale.ROOT);
        String ratioArg = barFractionOverride == null
                ? "nil"
                : String.format(Locale.ROOT, "%.3f", Math.max(0.05, Math.min(0.25, barFractionOverride)));
        return switch (norm) {
            case "on", "show", "true", "1", "wide", "slim", "21:9" ->
                    "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setCinema(true, " + ratioArg + ") end end)\n";
            case "off", "hide", "false", "0", "reset" ->
                    "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setCinema(false, nil) end end)\n";
            default ->
                    "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.setCinema(not tk.state.cinema, " + ratioArg + ") end end)\n";
        };
    }

    public static String buildAnnounceActionLua(String title, String message, int durationSeconds) {
        String safeTitle = (title == null || title.isBlank()) ? "BASSAPS お知らせ" : title.trim();
        String safeMsg = message == null ? "" : message.trim();
        int dur = clampAnnounceSeconds(durationSeconds);
        String titleEsc = ClientLuaService.escapeLuaString(safeTitle);
        String msgEsc = ClientLuaService.escapeLuaString(safeMsg);
        return "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.showAnnouncement(\""
                + titleEsc + "\", \"" + msgEsc + "\", " + dur + ") end end)\n";
    }

    public static String buildAnnounceClearActionLua() {
        return "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.clearAnnouncement() end end)\n";
    }

    public static String buildResetAllActionLua() {
        return "pcall(function() local tk = rawget(_G, \"__BASSAPS_TK\"); if tk ~= nil then tk.resetAll() end end)\n";
    }

    /**
     * Installs the idempotent client-side XLua runtime (_G.__BASSAPS_TK) and per-frame
     * callback (_G.__BASSAPS_TOOLKIT_TICK). Safe to re-send; preserves existing state
     * across re-installs and executes all Unity calls inside pcall guards.
     */
    public static String buildToolkitCoreLua() {
        return """
                pcall(function()
                    local UE = CS.UnityEngine
                    local UI = CS.UnityEngine.UI
                    local tk = rawget(_G, "__BASSAPS_TK")
                    if tk == nil then
                        tk = {
                            state = {
                                fpsTarget = nil,
                                origFps = nil,
                                origVsync = nil,
                                speed = nil,
                                prePauseSpeed = nil,
                                freecam = false,
                                freecamSpeed = 12.0,
                                freecamYaw = 0.0,
                                freecamPitch = 0.0,
                                freecamPos = nil,
                                freecamMainCam = nil,
                                freecamBrain = nil,
                                freecamBrainPrev = nil,
                                freecamDisabledComps = nil,
                                freecamCamObj = nil,
                                freecamCam = nil,
                                fov = nil,
                                origFov = nil,
                                origNear = nil,
                                ditherOff = false,
                                perfHud = false,
                                panelOpen = false,
                                prevCursorVis = nil,
                                prevCursorLock = nil,
                                scale = nil,
                                scaledTr = nil,
                                scaledOrig = nil,
                                moveSpeed = nil,
                                boostedEntity = nil,
                                boostedAnim = nil,
                                speedWorldStack = nil,
                                speedBattleStack = nil,
                                guideVisible = false,
                                guideBasePos = nil,
                                guideScale = 1.0,
                                guidePhase = 0.0,
                                guideScreenOpen = false,
                                cinema = false,
                                cinemaRatio = 0.125,
                                announceRemain = 0.0,
                                announceTotal = 0.0,
                                fpsSmooth = 60.0,
                                hudAccum = 0.0,
                                lastTickClock = 0.0
                            },
                            ui = {}
                        }
                        _G.__BASSAPS_TK = tk
                    end
                    local st = tk.state

                    local function isObjAlive(o)
                        if o == nil then return false end
                        local ok, eq = pcall(function() return o:Equals(nil) end)
                        if ok and eq == true then return false end
                        return true
                    end

                    local function keyDown(kc, name)
                        local ok, res = pcall(function() return UE.Input.GetKeyDown(kc) end)
                        if ok then return res == true end
                        local ok2, res2 = pcall(function() return UE.Input.GetKeyDown(name) end)
                        return ok2 and res2 == true
                    end

                    local function keyHeld(kc, name)
                        local ok, res = pcall(function() return UE.Input.GetKey(kc) end)
                        if ok then return res == true end
                        local ok2, res2 = pcall(function() return UE.Input.GetKey(name) end)
                        return ok2 and res2 == true
                    end

                    local function isTypingInInputField()
                        local ok, res = pcall(function()
                            local es = CS.UnityEngine.EventSystems.EventSystem.current
                            if es == nil then return false end
                            local sel = es.currentSelectedGameObject
                            if not isObjAlive(sel) then return false end
                            if sel:GetComponent(typeof(UI.InputField)) ~= nil then return true end
                            local nm = string.lower(tostring(sel.name or ""))
                            return string.find(nm, "input", 1, true) ~= nil
                        end)
                        return ok and res == true
                    end

                    local function resolveFont()
                        if isObjAlive(tk.ui.font) then return tk.ui.font end
                        local font = nil
                        pcall(function()
                            local vGo = UE.GameObject.Find("VersionText")
                            if isObjAlive(vGo) then
                                local vt = vGo:GetComponent("Text")
                                if vt ~= nil and vt.font ~= nil then font = vt.font end
                            end
                        end)
                        if font == nil then
                            pcall(function()
                                local root = UE.GameObject.Find("UIRoot")
                                if isObjAlive(root) then
                                    local t = root:GetComponentInChildren(typeof(UI.Text), true)
                                    if t ~= nil and t.font ~= nil then font = t.font end
                                end
                            end)
                        end
                        if font == nil then
                            pcall(function() font = UE.Resources.GetBuiltinResource(typeof(UE.Font), "LegacyRuntime.ttf") end)
                        end
                        if font == nil then
                            pcall(function() font = UE.Resources.GetBuiltinResource(typeof(UE.Font), "Arial.ttf") end)
                        end
                        tk.ui.font = font
                        return font
                    end

                    local function ensureCanvas()
                        if isObjAlive(tk.ui.canvasObj) then return tk.ui.canvasObj end
                        local existing = UE.GameObject.Find("__BASSAPS_TK_CANVAS")
                        if isObjAlive(existing) then
                            tk.ui.canvasObj = existing
                            return existing
                        end
                        local go = UE.GameObject("__BASSAPS_TK_CANVAS")
                        pcall(function() UE.Object.DontDestroyOnLoad(go) end)
                        local cv = go:AddComponent(typeof(UE.Canvas))
                        cv.renderMode = UE.RenderMode.ScreenSpaceOverlay
                        cv.sortingOrder = 32700
                        local scaler = go:AddComponent(typeof(UI.CanvasScaler))
                        scaler.uiScaleMode = UI.CanvasScaler.ScaleMode.ScaleWithScreenSize
                        scaler.referenceResolution = UE.Vector2(1920, 1080)
                        scaler.matchWidthOrHeight = 0.5
                        go:AddComponent(typeof(UI.GraphicRaycaster))
                        tk.ui.canvasObj = go
                        return go
                    end

                    local function makeRect(parent, name, axMin, ayMin, axMax, ayMax, px, py, sx, sy, color)
                        local go = UE.GameObject(name)
                        go.transform:SetParent(parent.transform, false)
                        local rt = go:AddComponent(typeof(UE.RectTransform))
                        rt.anchorMin = UE.Vector2(axMin, ayMin)
                        rt.anchorMax = UE.Vector2(axMax, ayMax)
                        rt.pivot = UE.Vector2(0.5, 0.5)
                        rt.anchoredPosition = UE.Vector2(px, py)
                        rt.sizeDelta = UE.Vector2(sx, sy)
                        local img = nil
                        if color ~= nil then
                            img = go:AddComponent(typeof(UI.Image))
                            img.color = color
                        end
                        return go, rt, img
                    end

                    local function makeText(parent, name, textStr, fontSize, align, color)
                        local go = UE.GameObject(name)
                        go.transform:SetParent(parent.transform, false)
                        local rt = go:AddComponent(typeof(UE.RectTransform))
                        rt.anchorMin = UE.Vector2(0, 0)
                        rt.anchorMax = UE.Vector2(1, 1)
                        rt.offsetMin = UE.Vector2(6, 2)
                        rt.offsetMax = UE.Vector2(-6, -2)
                        local txt = go:AddComponent(typeof(UI.Text))
                        local f = resolveFont()
                        if f ~= nil then txt.font = f end
                        txt.fontSize = fontSize
                        txt.supportRichText = true
                        txt.alignment = align
                        txt.color = color or UE.Color(0.95, 0.97, 1.0, 1.0)
                        pcall(function() txt.horizontalOverflow = UE.HorizontalWrapMode.Wrap end)
                        pcall(function() txt.verticalOverflow = UE.VerticalWrapMode.Overflow end)
                        txt.text = textStr or ""
                        return go, txt
                    end

                    local function makeButton(parent, label, x, y, w, h, bgColor, onClick)
                        local go, rt, img = makeRect(parent, "Btn_" .. label, 0, 1, 0, 1, x + w * 0.5, -y - h * 0.5, w, h, bgColor)
                        local btn = go:AddComponent(typeof(UI.Button))
                        btn.targetGraphic = img
                        local _, txt = makeText(go, "Label", label, 15, UE.TextAnchor.MiddleCenter, UE.Color(0.95, 0.97, 1.0, 1.0))
                        txt.raycastTarget = false
                        btn.onClick:AddListener(function()
                            pcall(onClick)
                            pcall(tk.refreshPanelStatus)
                        end)
                        return go, btn, img, txt
                    end

                    -- 1. FPS Unlock
                    function tk.applyFpsNow()
                        if st.fpsTarget == nil then return end
                        pcall(function()
                            if st.origFps == nil then st.origFps = UE.Application.targetFrameRate end
                            if st.origVsync == nil then st.origVsync = UE.QualitySettings.vSyncCount end
                            UE.QualitySettings.vSyncCount = 0
                            UE.Application.targetFrameRate = st.fpsTarget
                        end)
                    end

                    function tk.setFps(val)
                        if val == nil then
                            st.fpsTarget = nil
                            pcall(function()
                                if st.origVsync ~= nil then UE.QualitySettings.vSyncCount = st.origVsync end
                                if st.origFps ~= nil then UE.Application.targetFrameRate = st.origFps end
                            end)
                            return
                        end
                        st.fpsTarget = val
                        tk.applyFpsNow()
                    end

                    local function logTk(msg)
                        pcall(function() UE.Debug.Log("[BASSAPS_TK] " .. tostring(msg)) end)
                    end

                    -- Helper: resolve HSR native main camera (GlobalVars.s_MainCamera / CameraManager / Camera.main / allCameras)
                    local function getMainCamera()
                        local cam = nil
                        pcall(function() cam = CS.RPG.Client.GlobalVars.s_MainCamera end)
                        if isObjAlive(cam) then return cam end
                        pcall(function()
                            local cm = CS.RPG.Client.GlobalVars.s_CameraManager
                            if cm ~= nil then
                                cam = cm.ActiveCamera or cm.MainCamera
                            end
                        end)
                        if isObjAlive(cam) then return cam end
                        pcall(function() cam = UE.Camera.main end)
                        if isObjAlive(cam) then return cam end
                        pcall(function()
                            local all = UE.Camera.allCameras
                            if all ~= nil then
                                for i = 0, all.Length - 1 do
                                    local c = all[i]
                                    if isObjAlive(c) and c.enabled and not c.orthographic then
                                        local nm = string.lower(tostring(c.name or ""))
                                        if string.find(nm, "ui", 1, true) == nil then
                                            cam = c
                                            break
                                        end
                                    end
                                end
                            end
                        end)
                        if isObjAlive(cam) then return cam end
                        return nil
                    end

                    -- Helper: apply camera transform / FOV right before render (after LateUpdate / CinemachineBrain!)
                    local function applyCameraOverridesBeforeRender()
                        local mc = isObjAlive(st.freecamMainCam) and st.freecamMainCam or getMainCamera()
                        if not isObjAlive(mc) then return end
                        local basePos = mc.transform.position
                        if st.freecam then
                            pcall(function()
                                if isObjAlive(st.freecamBrain) and st.freecamBrain.enabled then
                                    st.freecamBrain.enabled = false
                                end
                                if st.freecamPos ~= nil then
                                    mc.transform.position = st.freecamPos
                                end
                                mc.transform.rotation = UE.Quaternion.Euler(st.freecamPitch, st.freecamYaw, 0)
                            end)
                        end
                        if st.fov ~= nil then
                            pcall(function()
                                if st.origFov == nil then st.origFov = mc.fieldOfView end
                                mc.fieldOfView = st.fov
                            end)
                        end
                        if st.ditherOff then
                            pcall(function()
                                if st.origNear == nil then st.origNear = mc.nearClipPlane end
                                mc.nearClipPlane = 0.05
                            end)
                        end
                        -- Sync any co-located non-UI world stack cameras (e.g. CRP overlay/effect cameras)
                        if st.freecam or st.fov ~= nil then
                            pcall(function()
                                local all = UE.Camera.allCameras
                                if all == nil then return end
                                for i = 0, all.Length - 1 do
                                    local c = all[i]
                                    if isObjAlive(c) and c ~= mc and c.enabled and not c.orthographic then
                                        local nm = string.lower(tostring(c.name or ""))
                                        if string.find(nm, "ui", 1, true) == nil and string.find(nm, "map", 1, true) == nil then
                                            local dist = UE.Vector3.Distance(c.transform.position, basePos)
                                            if dist < 0.25 then
                                                if st.freecam and st.freecamPos ~= nil then
                                                    c.transform.position = st.freecamPos
                                                    c.transform.rotation = UE.Quaternion.Euler(st.freecamPitch, st.freecamYaw, 0)
                                                end
                                                if st.fov ~= nil then
                                                    c.fieldOfView = st.fov
                                                end
                                            end
                                        end
                                    end
                                end
                            end)
                        end
                    end

                    _G.__BASSAPS_BEFORE_RENDER = applyCameraOverridesBeforeRender

                    -- Helper: resolve HSR native local player GameEntity
                    local function getLocalPlayerEntity()
                        local ent = nil
                        pcall(function() ent = CS.RPG.GameCore.AdventureStatic.GetLocalPlayer() end)
                        if ent ~= nil then return ent end
                        pcall(function() ent = CS.RPG.GameCore.AdventureStatic.GetLocalPlayerIncludeStoryPlayer(true) end)
                        return ent
                    end

                    -- Helper: apply a TimeScaleStack entry cleanly
                    local function applyStackSpeed(stack, val)
                        if stack == nil then return end
                        if val == nil then
                            pcall(function() stack:PublicPause(false) end)
                            pcall(function() stack:RemoveScaleByKey("bassaps_speed", false) end)
                        elseif val <= 0.001 then
                            pcall(function() stack:RemoveScaleByKey("bassaps_speed", false) end)
                            pcall(function() stack:PublicPause(true) end)
                        else
                            pcall(function() stack:PublicPause(false) end)
                            pcall(function() stack:RemoveScaleByKey("bassaps_speed", false) end)
                            pcall(function() stack:ScaleInfinitely(val, "bassaps_speed", 0, 0, nil, nil, 0, false) end)
                        end
                    end

                    -- 2. Speed / Slowmo / Freeze (Unity Time + HSR SimulateSpeedController + Adventure World + Battle World)
                    local function applyNativeSpeed(val)
                        pcall(function()
                            local sc = CS.RPG.Client.GlobalVars.s_SimulationController
                            if sc ~= nil then
                                if val == nil then
                                    applyStackSpeed(sc.SimulationTimeScaleStack, nil)
                                    pcall(function() sc:SetSimulationSpeed(1.0) end)
                                else
                                    pcall(function() sc:SetSimulationSpeedEnable(true) end)
                                    applyStackSpeed(sc.SimulationTimeScaleStack, val)
                                    if val > 0.001 then
                                        pcall(function() sc:SetSimulationSpeed(val) end)
                                        pcall(function() sc.SimulationSpeedInternal = val end)
                                    end
                                end
                            end
                        end)
                        -- Adventure GameWorld TimeScaleStack
                        pcall(function()
                            local ent = getLocalPlayerEntity()
                            local world = (ent ~= nil) and ent.OwnerWorldRef or nil
                            local ws = (world ~= nil) and world.TimeScaleStack or nil
                            if st.speedWorldStack ~= nil and st.speedWorldStack ~= ws then
                                applyStackSpeed(st.speedWorldStack, nil)
                                st.speedWorldStack = nil
                            end
                            if ws ~= nil then
                                applyStackSpeed(ws, val)
                                st.speedWorldStack = (val ~= nil) and ws or nil
                            end
                        end)
                        -- Battle GameWorld TimeScaleStack (BattleGamePhase.BattleInstanceRef.GameWorldRef)
                        pcall(function()
                            local gpm = CS.RPG.Client.GlobalVars.s_GamePhaseManager
                            local phase = (gpm ~= nil) and gpm:GetCurrentPhase() or nil
                            local bi = (phase ~= nil) and phase.BattleInstanceRef or nil
                            local bWorld = (bi ~= nil) and bi.GameWorldRef or nil
                            local bs = (bWorld ~= nil) and bWorld.TimeScaleStack or nil
                            if st.speedBattleStack ~= nil and st.speedBattleStack ~= bs then
                                applyStackSpeed(st.speedBattleStack, nil)
                                st.speedBattleStack = nil
                            end
                            if bs ~= nil then
                                applyStackSpeed(bs, val)
                                st.speedBattleStack = (val ~= nil) and bs or nil
                            end
                        end)
                    end

                    function tk.setSpeed(val)
                        if val == nil then
                            st.speed = nil
                            st.prePauseSpeed = nil
                            applyNativeSpeed(nil)
                            pcall(function() UE.Time.timeScale = 1.0 end)
                            return
                        end
                        local clamped = math.max(0.0, math.min(5.0, val))
                        st.speed = clamped
                        applyNativeSpeed(clamped)
                        pcall(function() UE.Time.timeScale = clamped end)
                    end

                    function tk.togglePause()
                        if st.speed ~= nil and st.speed <= 0.001 then
                            if st.prePauseSpeed ~= nil then
                                tk.setSpeed(st.prePauseSpeed)
                                st.prePauseSpeed = nil
                            else
                                tk.setSpeed(nil)
                            end
                        else
                            st.prePauseSpeed = st.speed
                            tk.setSpeed(0.0)
                        end
                    end

                    -- 3. Free Camera (takes over native HSR MainCamera by pausing PipelineCameraEngine & CinemachineBrain)
                    local function ensureFreecamBanner()
                        if isObjAlive(tk.ui.fcBanner) then return tk.ui.fcBanner end
                        local cv = ensureCanvas()
                        local root = makeRect(cv, "BASSAPS_FreecamBanner", 0.5, 0, 0.5, 0, 0, 34, 720, 34, UE.Color(0.05, 0.09, 0.16, 0.80))
                        pcall(function() root:GetComponent(typeof(UI.Image)).raycastTarget = false end)
                        local _, txt = makeText(root, "FcText", "<color=#38BDF8><b>FREE CAM ON</b></color>  WASD:移動 / E,Q:上下 / 右ドラッグ or IJKL:回転 / Shift:加速 / Z,X:ズーム / <b>F8:解除</b>", 14, UE.TextAnchor.MiddleCenter, UE.Color(0.95, 0.98, 1, 1))
                        txt.raycastTarget = false
                        tk.ui.fcBanner = root
                        root:SetActive(false)
                        return root
                    end

                    function tk.setFreecamSpeed(spd)
                        st.freecamSpeed = math.max(1.0, math.min(80.0, spd))
                    end

                    function tk.setFreecam(enable)
                        if enable then
                            if st.freecam and isObjAlive(st.freecamMainCam) then return end
                            local okFc, errFc = pcall(function()
                                local mainCam = getMainCamera()
                                if not isObjAlive(mainCam) then
                                    logTk("setFreecam(true): mainCam is nil")
                                    return
                                end
                                -- Pause HSR PipelineCameraEngine using official GM reason (try enum and int fallback)
                                pcall(function()
                                    local pipe = CS.RPG.Client.GlobalVars.s_PipelineCamera
                                    if pipe ~= nil then
                                        local okE = pcall(function()
                                            pipe:PauseCameraUpdate(true, CS.RPG.Client.CameraDataAndFlags.PauseMainCameraUpdateReason.GM)
                                        end)
                                        if not okE then
                                            pcall(function() pipe:PauseCameraUpdate(true, 2) end)
                                        end
                                        local brain = pipe.CinemachineBrainRef
                                        if isObjAlive(brain) then
                                            st.freecamBrain = brain
                                            st.freecamBrainPrev = brain.enabled
                                            brain.enabled = false
                                        end
                                    end
                                end)
                                -- Disable CinemachineBrain directly via string component name (always works in Unity/XLua)
                                if not isObjAlive(st.freecamBrain) then
                                    pcall(function()
                                        local brain = mainCam.gameObject:GetComponent("CinemachineBrain")
                                        if isObjAlive(brain) then
                                            st.freecamBrain = brain
                                            st.freecamBrainPrev = brain.enabled
                                            brain.enabled = false
                                        end
                                    end)
                                end
                                -- Also disable any Cinemachine/Follow MonoBehaviour on the MainCamera GameObject
                                st.freecamDisabledComps = {}
                                pcall(function()
                                    local mbs = mainCam.gameObject:GetComponents(typeof(UE.MonoBehaviour))
                                    if mbs ~= nil then
                                        for i = 0, mbs.Length - 1 do
                                            local mb = mbs[i]
                                            if isObjAlive(mb) and mb.enabled then
                                                local tn = string.lower(tostring(mb:GetType().Name or ""))
                                                if string.find(tn, "cinemachine", 1, true) ~= nil
                                                    or string.find(tn, "camcontroller", 1, true) ~= nil
                                                    or string.find(tn, "cameracontrol", 1, true) ~= nil
                                                    or string.find(tn, "freelook", 1, true) ~= nil then
                                                    mb.enabled = false
                                                    st.freecamDisabledComps[#st.freecamDisabledComps + 1] = mb
                                                end
                                            end
                                        end
                                    end
                                end)
                                local p = mainCam.transform.position
                                st.freecamPos = UE.Vector3(p.x, p.y, p.z)
                                local eu = mainCam.transform.eulerAngles
                                local pitch = eu.x
                                if pitch > 180 then pitch = pitch - 360 end
                                st.freecamPitch = math.max(-89, math.min(89, pitch))
                                st.freecamYaw = eu.y
                                st.freecamMainCam = mainCam
                                st.freecamCam = mainCam
                                st.freecam = true
                                local banner = ensureFreecamBanner()
                                banner:SetActive(rawget(_G, "__BASSAPS_UI_HIDDEN") ~= true)
                                logTk("freecam ON cam=" .. tostring(mainCam.name) .. " brain=" .. tostring(isObjAlive(st.freecamBrain)) .. " fov=" .. tostring(mainCam.fieldOfView))
                            end)
                            if not okFc then logTk("setFreecam error: " .. tostring(errFc)) end
                        else
                            st.freecam = false
                            pcall(function()
                                local pipe = CS.RPG.Client.GlobalVars.s_PipelineCamera
                                if pipe ~= nil then
                                    local okE = pcall(function()
                                        pipe:PauseCameraUpdate(false, CS.RPG.Client.CameraDataAndFlags.PauseMainCameraUpdateReason.GM)
                                    end)
                                    if not okE then
                                        pcall(function() pipe:PauseCameraUpdate(false, 2) end)
                                    end
                                end
                            end)
                            if isObjAlive(st.freecamBrain) then
                                pcall(function()
                                    st.freecamBrain.enabled = (st.freecamBrainPrev == nil) and true or st.freecamBrainPrev
                                end)
                            end
                            if st.freecamDisabledComps ~= nil then
                                for i = 1, #st.freecamDisabledComps do
                                    local mb = st.freecamDisabledComps[i]
                                    if isObjAlive(mb) then pcall(function() mb.enabled = true end) end
                                end
                            end
                            st.freecamDisabledComps = nil
                            st.freecamBrain = nil
                            st.freecamBrainPrev = nil
                            st.freecamMainCam = nil
                            st.freecamCam = nil
                            st.freecamPos = nil
                            if isObjAlive(tk.ui.fcBanner) then tk.ui.fcBanner:SetActive(false) end
                            logTk("freecam OFF")
                        end
                    end

                    function tk.toggleFreecam()
                        tk.setFreecam(not st.freecam)
                    end

                    local function tickFreecam(dt)
                        if not st.freecam then return end
                        local cam = isObjAlive(st.freecamMainCam) and st.freecamMainCam or getMainCamera()
                        if not isObjAlive(cam) then
                            tk.setFreecam(false)
                            return
                        end
                        st.freecamMainCam = cam
                        st.freecamCam = cam
                        if isObjAlive(tk.ui.fcBanner) then
                            local hideUi = rawget(_G, "__BASSAPS_UI_HIDDEN") == true
                            if tk.ui.fcBanner.activeSelf ~= (not hideUi) then
                                tk.ui.fcBanner:SetActive(not hideUi)
                            end
                        end
                        -- Ensure CinemachineBrain stays disabled while freecam is active
                        if isObjAlive(st.freecamBrain) and st.freecamBrain.enabled then
                            pcall(function() st.freecamBrain.enabled = false end)
                        end
                        pcall(function()
                            local tr = cam.transform
                            if not isTypingInInputField() then
                                local sens = 2.6
                                if UE.Input.GetMouseButton(1) then
                                    local mx = UE.Input.GetAxis("Mouse X") or 0
                                    local my = UE.Input.GetAxis("Mouse Y") or 0
                                    st.freecamYaw = st.freecamYaw + mx * sens
                                    st.freecamPitch = math.max(-89, math.min(89, st.freecamPitch - my * sens))
                                end
                                local rotSpd = 85.0 * dt
                                if keyHeld(UE.KeyCode.J, "j") then st.freecamYaw = st.freecamYaw - rotSpd end
                                if keyHeld(UE.KeyCode.L, "l") then st.freecamYaw = st.freecamYaw + rotSpd end
                                if keyHeld(UE.KeyCode.I, "i") then st.freecamPitch = math.max(-89, st.freecamPitch - rotSpd) end
                                if keyHeld(UE.KeyCode.K, "k") then st.freecamPitch = math.min(89, st.freecamPitch + rotSpd) end

                                local wheel = 0
                                pcall(function() wheel = UE.Input.GetAxis("Mouse ScrollWheel") or 0 end)
                                if wheel > 0.01 or keyDown(UE.KeyCode.RightBracket, "]") then
                                    st.freecamSpeed = math.min(80.0, st.freecamSpeed * 1.2)
                                elseif wheel < -0.01 or keyDown(UE.KeyCode.LeftBracket, "[") then
                                    st.freecamSpeed = math.max(1.0, st.freecamSpeed / 1.2)
                                end

                                local mult = 1.0
                                if keyHeld(UE.KeyCode.LeftShift, "left shift") then mult = 3.0
                                elseif keyHeld(UE.KeyCode.LeftAlt, "left alt") then mult = 0.25 end
                                local spd = st.freecamSpeed * mult * dt

                                local rot = UE.Quaternion.Euler(st.freecamPitch, st.freecamYaw, 0)
                                local fwd = rot * UE.Vector3(0, 0, 1)
                                local right = rot * UE.Vector3(1, 0, 0)
                                local move = UE.Vector3(0, 0, 0)
                                if keyHeld(UE.KeyCode.W, "w") or keyHeld(UE.KeyCode.UpArrow, "up") then move = move + fwd end
                                if keyHeld(UE.KeyCode.S, "s") or keyHeld(UE.KeyCode.DownArrow, "down") then move = move - fwd end
                                if keyHeld(UE.KeyCode.D, "d") or keyHeld(UE.KeyCode.RightArrow, "right") then move = move + right end
                                if keyHeld(UE.KeyCode.A, "a") or keyHeld(UE.KeyCode.LeftArrow, "left") then move = move - right end
                                if keyHeld(UE.KeyCode.E, "e") or keyHeld(UE.KeyCode.Space, "space") then move = move + UE.Vector3(0, 1, 0) end
                                if keyHeld(UE.KeyCode.Q, "q") or keyHeld(UE.KeyCode.LeftControl, "left ctrl") then move = move - UE.Vector3(0, 1, 0) end
                                if st.freecamPos == nil then st.freecamPos = tr.position end
                                st.freecamPos = st.freecamPos + move * spd

                                if keyHeld(UE.KeyCode.Z, "z") then
                                    local nf = math.max(15.0, (cam.fieldOfView or 60.0) - 35.0 * dt)
                                    cam.fieldOfView = nf
                                    st.fov = nf
                                elseif keyHeld(UE.KeyCode.X, "x") then
                                    local nf = math.min(120.0, (cam.fieldOfView or 60.0) + 35.0 * dt)
                                    cam.fieldOfView = nf
                                    st.fov = nf
                                end
                            end
                            -- Always enforce stored freecam transform right before render
                            if st.freecamPos ~= nil then
                                tr.position = st.freecamPos
                            end
                            tr.rotation = UE.Quaternion.Euler(st.freecamPitch, st.freecamYaw, 0)
                        end)
                    end

                    -- 4. FOV & Close-up Dither Disable
                    function tk.setFov(val)
                        if val == nil then
                            st.fov = nil
                            pcall(function()
                                local mc = getMainCamera()
                                if isObjAlive(mc) and st.origFov ~= nil then mc.fieldOfView = st.origFov end
                            end)
                            logTk("fov RESET")
                            return
                        end
                        local clamped = math.max(15.0, math.min(120.0, val))
                        st.fov = clamped
                        applyCameraOverridesBeforeRender()
                        local mc = getMainCamera()
                        logTk("fov SET=" .. tostring(clamped) .. " cam=" .. tostring(isObjAlive(mc) and mc.name or "nil"))
                    end

                    local function applyDitherDisable()
                        pcall(function()
                            UE.Shader.SetGlobalFloat("_UseDitherAlpha", 0.0)
                            UE.Shader.SetGlobalFloat("_DitherAlpha", 1.0)
                        end)
                        pcall(function()
                            local mc = getMainCamera()
                            if isObjAlive(mc) then
                                if st.origNear == nil then st.origNear = mc.nearClipPlane end
                                mc.nearClipPlane = 0.05
                            end
                        end)
                        pcall(function()
                            local smrs = UE.Object.FindObjectsOfType(typeof(UE.SkinnedMeshRenderer))
                            if smrs ~= nil then
                                for i = 0, smrs.Length - 1 do
                                    local r = smrs[i]
                                    if isObjAlive(r) and r.enabled then
                                        local mats = r.materials
                                        if mats ~= nil then
                                            for mi = 0, mats.Length - 1 do
                                                local m = mats[mi]
                                                if m ~= nil then
                                                    if m:HasProperty("_UseDitherAlpha") then m:SetFloat("_UseDitherAlpha", 0.0) end
                                                    if m:HasProperty("_DitherAlpha") then m:SetFloat("_DitherAlpha", 1.0) end
                                                end
                                            end
                                        end
                                    end
                                end
                            end
                        end)
                    end

                    function tk.setDitherDisabled(disable)
                        st.ditherOff = disable == true
                        if st.ditherOff then
                            applyDitherDisable()
                        else
                            pcall(function()
                                local mc = getMainCamera()
                                if isObjAlive(mc) and st.origNear ~= nil then mc.nearClipPlane = st.origNear end
                            end)
                        end
                    end

                    -- 8 & 9 helper: Find active field player avatar (native AdventureStatic.GetLocalPlayer first!)
                    local function findPlayerAvatar()
                        local bestTr = nil
                        local bestAnim = nil
                        local bestEnt = getLocalPlayerEntity()
                        if bestEnt ~= nil then
                            pcall(function()
                                local go = bestEnt.UnityGO
                                if isObjAlive(go) then
                                    bestTr = go.transform
                                    bestAnim = go:GetComponentInChildren(typeof(UE.Animator), true)
                                end
                            end)
                        end
                        if isObjAlive(bestTr) then
                            return bestTr, bestAnim, bestEnt
                        end
                        return nil, nil, bestEnt
                    end

                    -- 8. Character Scale (mini / giant)
                    local function restoreScaledAvatar()
                        if isObjAlive(st.scaledTr) and st.scaledOrig ~= nil then
                            pcall(function() st.scaledTr.localScale = st.scaledOrig end)
                        end
                        st.scaledTr = nil
                        st.scaledOrig = nil
                    end

                    local function applyScaleNow()
                        if st.scale == nil then return end
                        local tr = findPlayerAvatar()
                        if not isObjAlive(tr) then return end
                        if st.scaledTr ~= tr then
                            restoreScaledAvatar()
                            st.scaledTr = tr
                            st.scaledOrig = UE.Vector3(1, 1, 1)
                            pcall(function()
                                local ls = tr.localScale
                                st.scaledOrig = UE.Vector3(ls.x, ls.y, ls.z)
                            end)
                        end
                        pcall(function()
                            tr.localScale = UE.Vector3(st.scale, st.scale, st.scale)
                        end)
                    end

                    function tk.setScale(val)
                        if val == nil then
                            st.scale = nil
                            restoreScaledAvatar()
                            return
                        end
                        st.scale = math.max(0.2, math.min(5.0, val))
                        applyScaleNow()
                    end

                    -- 9. Overworld Fast Dash / MoveSpeed (native LocalPlayer GameEntity.TimeScaleStack!)
                    local function restoreMoveSpeedEntity()
                        if st.boostedEntity ~= nil then
                            pcall(function()
                                if st.boostedEntity.TimeScaleStack ~= nil then
                                    st.boostedEntity.TimeScaleStack:RemoveScaleByKey("bassaps_ms", false)
                                end
                            end)
                            st.boostedEntity = nil
                        end
                        if isObjAlive(st.boostedAnim) then
                            pcall(function() st.boostedAnim.speed = 1.0 end)
                        end
                        st.boostedAnim = nil
                    end

                    local function applyMoveSpeedNow()
                        if st.moveSpeed == nil or st.moveSpeed <= 1.01 then
                            restoreMoveSpeedEntity()
                            return
                        end
                        local ent = getLocalPlayerEntity()
                        if ent == nil then return end
                        if st.boostedEntity ~= nil and st.boostedEntity ~= ent then
                            restoreMoveSpeedEntity()
                        end
                        pcall(function()
                            if ent.TimeScaleStack ~= nil then
                                ent.TimeScaleStack:RemoveScaleByKey("bassaps_ms", false)
                                ent.TimeScaleStack:ScaleInfinitely(st.moveSpeed, "bassaps_ms", 0, 0, nil, nil, 0, false)
                                st.boostedEntity = ent
                            end
                        end)
                    end

                    function tk.setMoveSpeed(val)
                        if val == nil or val <= 1.01 then
                            st.moveSpeed = nil
                            restoreMoveSpeedEntity()
                            return
                        end
                        st.moveSpeed = math.max(1.0, math.min(3.0, val))
                        applyMoveSpeedNow()
                    end

                    local function tickMoveSpeed(dt)
                        if st.moveSpeed == nil or st.moveSpeed <= 1.01 then return end
                        if st.freecam then
                            restoreMoveSpeedEntity()
                            return
                        end
                        if st.speed ~= nil and st.speed <= 0.001 then return end
                        local ent = getLocalPlayerEntity()
                        if ent ~= nil and ent ~= st.boostedEntity then
                            applyMoveSpeedNow()
                        end
                    end

                    -- Export shared helpers & core ticks to Part 2 (UI / GuideBoard / Tick)
                    tk._h = {
                        isObjAlive = isObjAlive,
                        keyDown = keyDown,
                        keyHeld = keyHeld,
                        isTypingInInputField = isTypingInInputField,
                        ensureCanvas = ensureCanvas,
                        makeRect = makeRect,
                        makeText = makeText,
                        makeButton = makeButton,
                        logTk = logTk,
                        getMainCamera = getMainCamera,
                        findPlayerAvatar = findPlayerAvatar,
                        applyNativeSpeed = applyNativeSpeed,
                        applyDitherDisable = applyDitherDisable,
                        applyScaleNow = applyScaleNow,
                        applyCameraOverridesBeforeRender = applyCameraOverridesBeforeRender,
                        tickFreecam = tickFreecam,
                        tickMoveSpeed = tickMoveSpeed
                    }
                end)
                """;
    }

    /**
     * Part 2 of client-side XLua runtime: Cinema bars, Perf HUD, Announcement banner,
     * F9 Quick Panel, 3D Hologram & 2D Guide Signboard, resetAll, and per-frame tick.
     * Kept separate from Part 1 so every packet stays well below KCP limits and Lua's 200-local cap.
     */
    public static String buildToolkitUiLua() {
        return """
                pcall(function()
                    local UE = CS.UnityEngine
                    local UI = CS.UnityEngine.UI
                    local tk = rawget(_G, "__BASSAPS_TK")
                    if tk == nil or tk._h == nil then return end
                    local st = tk.state
                    local h = tk._h
                    local isObjAlive = h.isObjAlive
                    local keyDown = h.keyDown
                    local ensureCanvas = h.ensureCanvas
                    local makeRect = h.makeRect
                    local makeText = h.makeText
                    local makeButton = h.makeButton
                    local logTk = h.logTk
                    local getMainCamera = h.getMainCamera
                    local findPlayerAvatar = h.findPlayerAvatar
                    local applyNativeSpeed = h.applyNativeSpeed
                    local applyDitherDisable = h.applyDitherDisable
                    local applyScaleNow = h.applyScaleNow
                    local applyCameraOverridesBeforeRender = h.applyCameraOverridesBeforeRender
                    local tickFreecam = h.tickFreecam
                    local tickMoveSpeed = h.tickMoveSpeed

                    -- 10. Cinematic 21:9 Letterbox Bars (kept visible even during F10 HideUI!)
                    local function ensureCinemaUi()
                        if isObjAlive(tk.ui.cinemaRoot) then return tk.ui.cinemaRoot end
                        local cv = ensureCanvas()
                        local root = makeRect(cv, "BASSAPS_Cinema", 0, 0, 1, 1, 0, 0, 0, 0, nil)
                        root.transform:SetAsFirstSibling()
                        local topGo, topRt = makeRect(root, "TopBar", 0, 1 - st.cinemaRatio, 1, 1, 0, 0, 0, 0, UE.Color(0, 0, 0, 1))
                        local botGo, botRt = makeRect(root, "BotBar", 0, 0, 1, st.cinemaRatio, 0, 0, 0, 0, UE.Color(0, 0, 0, 1))
                        pcall(function()
                            topGo:GetComponent(typeof(UI.Image)).raycastTarget = false
                            botGo:GetComponent(typeof(UI.Image)).raycastTarget = false
                        end)
                        tk.ui.cinemaRoot = root
                        tk.ui.cinemaTopRt = topRt
                        tk.ui.cinemaBotRt = botRt
                        root:SetActive(false)
                        return root
                    end

                    function tk.setCinema(enable, ratio)
                        if ratio ~= nil then
                            st.cinemaRatio = math.max(0.05, math.min(0.25, ratio))
                        end
                        st.cinema = enable == true
                        local root = ensureCinemaUi()
                        if isObjAlive(tk.ui.cinemaTopRt) and isObjAlive(tk.ui.cinemaBotRt) then
                            tk.ui.cinemaTopRt.anchorMin = UE.Vector2(0, 1 - st.cinemaRatio)
                            tk.ui.cinemaBotRt.anchorMax = UE.Vector2(1, st.cinemaRatio)
                        end
                        root:SetActive(st.cinema)
                    end

                    -- 5. Realtime Performance / Coordinates HUD
                    local function ensurePerfHudUi()
                        if isObjAlive(tk.ui.hudRoot) then return tk.ui.hudRoot end
                        local cv = ensureCanvas()
                        local root = makeRect(cv, "BASSAPS_PerfHud", 0, 1, 0, 1, 168, -74, 312, 122, UE.Color(0.05, 0.08, 0.14, 0.78))
                        pcall(function() root:GetComponent(typeof(UI.Image)).raycastTarget = false end)
                        local bar = makeRect(root, "Accent", 0, 1, 1, 1, 0, -2, 0, 4, UE.Color(0.22, 0.74, 0.97, 0.95))
                        pcall(function() bar:GetComponent(typeof(UI.Image)).raycastTarget = false end)
                        local _, txt = makeText(root, "HudText", "", 15, UE.TextAnchor.UpperLeft, UE.Color(0.92, 0.96, 1.0, 1.0))
                        txt.raycastTarget = false
                        txt.rectTransform.offsetMin = UE.Vector2(10, 6)
                        txt.rectTransform.offsetMax = UE.Vector2(-10, -8)
                        tk.ui.hudRoot = root
                        tk.ui.hudText = txt
                        root:SetActive(false)
                        return root
                    end

                    function tk.setPerfHud(enable)
                        st.perfHud = enable == true
                        local root = ensurePerfHudUi()
                        local hideUi = rawget(_G, "__BASSAPS_UI_HIDDEN") == true
                        root:SetActive(st.perfHud and not hideUi)
                    end

                    local function updatePerfHud(dt)
                        if not st.perfHud then return end
                        local root = ensurePerfHudUi()
                        local hideUi = rawget(_G, "__BASSAPS_UI_HIDDEN") == true
                        if root.activeSelf ~= (not hideUi) then root:SetActive(not hideUi) end
                        if hideUi then return end
                        st.hudAccum = st.hudAccum + dt
                        if st.hudAccum < 0.20 then return end
                        st.hudAccum = 0.0
                        pcall(function()
                            local fps = math.floor(st.fpsSmooth + 0.5)
                            local ms = st.fpsSmooth > 0.1 and (1000.0 / st.fpsSmooth) or 0.0
                            local spdStr = "GAME"
                            if st.speed ~= nil then
                                spdStr = (st.speed <= 0.001) and "PAUSE" or string.format("%.2fx", st.speed)
                            end
                            local cam = getMainCamera()
                            local posStr = "--"
                            local fovCur = st.fov or 60.0
                            if isObjAlive(cam) then
                                local p = cam.transform.position
                                posStr = string.format("%.1f, %.1f, %.1f", p.x, p.y, p.z)
                                fovCur = cam.fieldOfView or fovCur
                            end
                            local scaleStr = st.scale ~= nil and string.format("%.2fx", st.scale) or "1.0x"
                            local dashStr = st.moveSpeed ~= nil and string.format("%.1fx", st.moveSpeed) or "1.0x"
                            local camMode = st.freecam and "<color=#38BDF8>FREE</color>" or "NORMAL"
                            tk.ui.hudText.text = string.format(
                                "<color=#38BDF8><b>BASSAPS HUD</b></color>  <color=#F472B6>%d FPS</color> (%.1fms)\\n"
                                .. "速度: <b>%s</b>  FOV: <b>%.0f</b>  CAM: %s\\n"
                                .. "サイズ: %s  ダッシュ: %s  接近透明OFF: %s\\n"
                                .. "座標: %s",
                                fps, ms, spdStr, fovCur, camMode, scaleStr, dashStr,
                                st.ditherOff and "ON" or "OFF", posStr
                            )
                        end)
                    end

                    -- 7. Realtime Server-Wide Announcement Telop Banner
                    local function ensureAnnounceUi()
                        if isObjAlive(tk.ui.annRoot) then return tk.ui.annRoot end
                        local cv = ensureCanvas()
                        local root = makeRect(cv, "BASSAPS_Announce", 0.5, 1, 0.5, 1, 0, -82, 920, 96, UE.Color(0.05, 0.09, 0.16, 0.92))
                        local cg = root:AddComponent(typeof(UE.CanvasGroup))
                        cg.blocksRaycasts = false
                        local topLine = makeRect(root, "TopLine", 0, 1, 1, 1, 0, -2, 0, 4, UE.Color(0.22, 0.74, 0.97, 1.0))
                        local botLine = makeRect(root, "BotLine", 0, 0, 1, 0, 0, 2, 0, 3, UE.Color(0.78, 0.45, 0.67, 0.95))
                        pcall(function()
                            root:GetComponent(typeof(UI.Image)).raycastTarget = false
                            topLine:GetComponent(typeof(UI.Image)).raycastTarget = false
                            botLine:GetComponent(typeof(UI.Image)).raycastTarget = false
                        end)
                        local _, txt = makeText(root, "AnnText", "", 22, UE.TextAnchor.MiddleCenter, UE.Color(1, 1, 1, 1))
                        txt.raycastTarget = false
                        tk.ui.annRoot = root
                        tk.ui.annCg = cg
                        tk.ui.annText = txt
                        root:SetActive(false)
                        return root
                    end

                    function tk.showAnnouncement(title, msg, durationSec)
                        local root = ensureAnnounceUi()
                        local dur = math.max(1.0, math.min(60.0, durationSec or 8.0))
                        st.announceTotal = dur
                        st.announceRemain = dur
                        tk.ui.annText.text = string.format(
                            "<color=#38BDF8><b>【%s】</b></color>\\n<size=20>%s</size>",
                            tostring(title or "BASSAPS お知らせ"),
                            tostring(msg or "")
                        )
                        tk.ui.annCg.alpha = 1.0
                        root.transform:SetAsLastSibling()
                        root:SetActive(true)
                    end

                    function tk.clearAnnouncement()
                        st.announceRemain = 0.0
                        if isObjAlive(tk.ui.annRoot) then tk.ui.annRoot:SetActive(false) end
                    end

                    local function tickAnnouncement(dt)
                        if st.announceRemain <= 0 then return end
                        st.announceRemain = st.announceRemain - dt
                        if not isObjAlive(tk.ui.annRoot) then return end
                        if st.announceRemain <= 0 then
                            st.announceRemain = 0
                            tk.ui.annRoot:SetActive(false)
                        elseif st.announceRemain < 0.6 then
                            tk.ui.annCg.alpha = math.max(0, st.announceRemain / 0.6)
                        else
                            tk.ui.annCg.alpha = 1.0
                        end
                    end

                    -- 6. In-Game Floating BASSAPS Quick Panel (F9)
                    function tk.refreshPanelStatus()
                        if not isObjAlive(tk.ui.panelStatus) then return end
                        local fpsStr = st.fpsTarget == nil and "標準" or (st.fpsTarget < 0 and "無制限" or tostring(st.fpsTarget))
                        local spdStr = st.speed == nil and "標準" or (st.speed <= 0.001 and "一時停止" or string.format("%.2fx", st.speed))
                        local fovStr = st.fov == nil and "標準" or string.format("%.0f", st.fov)
                        local scStr = st.scale == nil and "1.0x" or string.format("%.2fx", st.scale)
                        local mvStr = st.moveSpeed == nil and "1.0x" or string.format("%.1fx", st.moveSpeed)
                        tk.ui.panelStatus.text = string.format(
                            "<color=#94A3B8>FPS:%s | 速度:%s | FOV:%s | サイズ:%s | ダッシュ:%s\\n"
                            .. "カメラ:%s | 透明OFF:%s | 黒帯:%s | HUD:%s\\n"
                            .. "キー: F7=一時停止  F8=フリーカメラ  F9=パネル  F10=UI非表示</color>",
                            fpsStr, spdStr, fovStr, scStr, mvStr,
                            st.freecam and "FREE" or "OFF",
                            st.ditherOff and "ON" or "OFF",
                            st.cinema and "ON" or "OFF",
                            st.perfHud and "ON" or "OFF"
                        )
                    end

                    local function ensurePanelUi()
                        if isObjAlive(tk.ui.panelRoot) then return tk.ui.panelRoot end
                        local cv = ensureCanvas()
                        local panelW, panelH = 446, 468
                        local root = makeRect(cv, "BASSAPS_QuickPanel", 1, 1, 1, 1, -panelW * 0.5 - 24, -panelH * 0.5 - 24, panelW, panelH, UE.Color(0.06, 0.09, 0.16, 0.92))
                        makeRect(root, "TopAccent", 0, 1, 1, 1, 0, -2, 0, 4, UE.Color(0.22, 0.74, 0.97, 1.0))

                        local header = makeRect(root, "Header", 0, 1, 1, 1, 0, -24, 0, 40, UE.Color(0.09, 0.14, 0.24, 0.95))
                        makeText(header, "Title", "<color=#38BDF8><b>BASSAPS</b></color> <color=#C673AA><b>QUICK PANEL</b></color>  <size=13><color=#94A3B8>(F9)</color></size>", 18, UE.TextAnchor.MiddleLeft, UE.Color(1,1,1,1))

                        local bgBtn = UE.Color(0.14, 0.20, 0.32, 0.95)
                        local bgAccent = UE.Color(0.07, 0.38, 0.56, 0.95)
                        local bgWarn = UE.Color(0.55, 0.18, 0.28, 0.95)

                        local function addSection(label, y)
                            local sec = makeRect(root, "Sec_" .. y, 0, 1, 1, 1, 0, -y - 10, -24, 20, nil)
                            makeText(sec, "Txt", "<color=#7DD3FC><b>" .. label .. "</b></color>", 14, UE.TextAnchor.MiddleLeft, UE.Color(1,1,1,1))
                        end

                        -- Section 1: FPS
                        addSection("FPS 上限解放", 50)
                        makeButton(root, "60",   14, 74, 78, 30, bgBtn, function() tk.setFps(60) end)
                        makeButton(root, "120",  98, 74, 78, 30, bgAccent, function() tk.setFps(120) end)
                        makeButton(root, "144", 182, 74, 78, 30, bgAccent, function() tk.setFps(144) end)
                        makeButton(root, "無制限", 266, 74, 80, 30, bgBtn, function() tk.setFps(-1) end)
                        makeButton(root, "標準", 352, 74, 80, 30, bgBtn, function() tk.setFps(nil) end)

                        -- Section 2: Speed
                        addSection("速度 / スロー / 一時停止 (F7)", 112)
                        makeButton(root, "停止",  14, 136, 56, 30, bgWarn, function() tk.togglePause() end)
                        makeButton(root, "0.25x", 74, 136, 58, 30, bgBtn, function() tk.setSpeed(0.25) end)
                        makeButton(root, "0.5x", 136, 136, 54, 30, bgBtn, function() tk.setSpeed(0.5) end)
                        makeButton(root, "1x",   194, 136, 48, 30, bgBtn, function() tk.setSpeed(nil) end)
                        makeButton(root, "2x",   246, 136, 56, 30, bgAccent, function() tk.setSpeed(2.0) end)
                        makeButton(root, "3x",   306, 136, 58, 30, bgAccent, function() tk.setSpeed(3.0) end)
                        makeButton(root, "4x",   368, 136, 64, 30, bgAccent, function() tk.setSpeed(4.0) end)

                        -- Section 3: Photo & Camera
                        addSection("撮影 / カメラ / 表示ツール", 174)
                        makeButton(root, "UI非表示(F10)", 14, 198, 134, 32, bgAccent, function()
                            local fn = rawget(_G, "__BASSAPS_SET_UI")
                            if fn ~= nil then fn(not (rawget(_G, "__BASSAPS_UI_HIDDEN") == true), false, false) end
                        end)
                        makeButton(root, "フリーカメラ(F8)", 154, 198, 138, 32, bgAccent, function() tk.toggleFreecam() end)
                        makeButton(root, "接近透明OFF", 298, 198, 134, 32, bgBtn, function() tk.setDitherDisabled(not st.ditherOff) end)

                        makeButton(root, "映画黒帯 21:9", 14, 236, 134, 30, bgBtn, function() tk.setCinema(not st.cinema, nil) end)
                        makeButton(root, "統計HUD", 154, 236, 94, 30, bgBtn, function() tk.setPerfHud(not st.perfHud) end)
                        makeButton(root, "FOV -5", 254, 236, 58, 30, bgBtn, function()
                            local mc = getMainCamera()
                            local cur = st.fov or (isObjAlive(mc) and mc.fieldOfView or 60)
                            tk.setFov(cur - 5)
                        end)
                        makeButton(root, "戻", 316, 236, 52, 30, bgBtn, function() tk.setFov(nil) end)
                        makeButton(root, "FOV +5", 372, 236, 60, 30, bgBtn, function()
                            local mc = getMainCamera()
                            local cur = st.fov or (isObjAlive(mc) and mc.fieldOfView or 60)
                            tk.setFov(cur + 5)
                        end)

                        -- Section 4: Character Scale & Overworld Dash
                        addSection("キャラサイズ ＆ 探索ダッシュ", 274)
                        makeButton(root, "ミニ0.5x", 14, 298, 82, 30, bgBtn, function() tk.setScale(0.5) end)
                        makeButton(root, "標準1x",  100, 298, 72, 30, bgBtn, function() tk.setScale(nil) end)
                        makeButton(root, "大2x",    176, 298, 62, 30, bgBtn, function() tk.setScale(2.0) end)
                        makeButton(root, "巨人3x",  242, 298, 72, 30, bgBtn, function() tk.setScale(3.0) end)
                        makeButton(root, "走1x",    320, 298, 52, 30, bgBtn, function() tk.setMoveSpeed(nil) end)
                        makeButton(root, "爆速",    376, 298, 56, 30, bgAccent, function()
                            if st.moveSpeed ~= nil and st.moveSpeed >= 2.2 then tk.setMoveSpeed(nil)
                            elseif st.moveSpeed ~= nil and st.moveSpeed >= 1.4 then tk.setMoveSpeed(2.4)
                            else tk.setMoveSpeed(1.6) end
                        end)

                        -- Footer actions
                        makeButton(root, "全設定リセット", 14, 342, 204, 34, bgWarn, function() tk.resetAll() end)
                        makeButton(root, "パネルを閉じる (F9)", 226, 342, 206, 34, bgBtn, function() tk.setPanel(false) end)

                        local statBox = makeRect(root, "StatusBox", 0, 0, 1, 0, 0, 44, -24, 72, UE.Color(0.03, 0.05, 0.10, 0.85))
                        local _, statTxt = makeText(statBox, "StatusTxt", "", 13, UE.TextAnchor.MiddleLeft, UE.Color(0.85, 0.90, 0.98, 1.0))
                        tk.ui.panelRoot = root
                        tk.ui.panelStatus = statTxt
                        root:SetActive(false)
                        return root
                    end

                    function tk.setPanel(open)
                        local root = ensurePanelUi()
                        st.panelOpen = open == true
                        root.transform:SetAsLastSibling()
                        root:SetActive(st.panelOpen)
                        if st.panelOpen then
                            tk.refreshPanelStatus()
                            pcall(function()
                                st.prevCursorVis = UE.Cursor.visible
                                st.prevCursorLock = UE.Cursor.lockState
                                UE.Cursor.visible = true
                                UE.Cursor.lockState = UE.CursorLockMode.None
                            end)
                        else
                            pcall(function()
                                if st.prevCursorLock ~= nil then UE.Cursor.lockState = st.prevCursorLock end
                                if st.prevCursorVis ~= nil then UE.Cursor.visible = st.prevCursorVis end
                            end)
                        end
                    end

                    -- 11. 3D Hologram Guide Signboard & 2D Expanded Guide Modal
                    local function applyGuideTextureToUi()
                        if not isObjAlive(tk.ui.guideTex) then return end
                        if isObjAlive(tk.ui.guideRaw3d) then
                            pcall(function() tk.ui.guideRaw3d.texture = tk.ui.guideTex end)
                        end
                        if isObjAlive(tk.ui.guideRaw2d) then
                            pcall(function() tk.ui.guideRaw2d.texture = tk.ui.guideTex end)
                        end
                    end

                    function tk.commitGuideTexture()
                        local okC, errC = pcall(function()
                            local chunks = rawget(_G, "__BASSAPS_SIGN_CHUNKS")
                            if chunks == nil or #chunks == 0 then
                                logTk("commitGuideTexture: no chunks")
                                return
                            end
                            local b64 = table.concat(chunks)
                            _G.__BASSAPS_SIGN_CHUNKS = nil
                            logTk("commitGuideTexture: b64len=" .. tostring(#b64))
                            local bytes = CS.System.Convert.FromBase64String(b64)
                            if bytes == nil then
                                logTk("commitGuideTexture: FromBase64String nil")
                                return
                            end
                            local tex = UE.Texture2D(2, 2)
                            local okLoad = UE.ImageConversion.LoadImage(tex, bytes)
                            if okLoad then
                                if isObjAlive(tk.ui.guideTex) then
                                    pcall(function() UE.Object.Destroy(tk.ui.guideTex) end)
                                end
                                tk.ui.guideTex = tex
                                applyGuideTextureToUi()
                                logTk("guide texture loaded: " .. tostring(tex.width) .. "x" .. tostring(tex.height))
                            else
                                logTk("guide texture LoadImage failed")
                            end
                        end)
                        if not okC then logTk("commitGuideTexture error: " .. tostring(errC)) end
                    end

                    local function ensureGuideBoard3d()
                        if isObjAlive(tk.ui.guideRoot3d) then return tk.ui.guideRoot3d end
                        local existing = UE.GameObject.Find("__BASSAPS_GUIDE_BOARD_3D")
                        if isObjAlive(existing) then
                            pcall(function() UE.Object.Destroy(existing) end)
                        end
                        local go = UE.GameObject("__BASSAPS_GUIDE_BOARD_3D")
                        local attachedToC3d = false
                        pcall(function()
                            local c3d = CS.RPG.Client.GlobalVars.s_Canvas3D
                            if isObjAlive(c3d) then
                                go.transform:SetParent(c3d.transform, false)
                                go.layer = c3d.gameObject.layer
                                attachedToC3d = true
                            end
                        end)
                        if not attachedToC3d then
                            pcall(function() UE.Object.DontDestroyOnLoad(go) end)
                            local cv = go:AddComponent(typeof(UE.Canvas))
                            cv.renderMode = UE.RenderMode.WorldSpace
                            cv.sortingOrder = 15
                            local mc = getMainCamera()
                            if isObjAlive(mc) then cv.worldCamera = mc end
                            tk.ui.guideCanvas3d = cv
                        else
                            tk.ui.guideCanvas3d = nil
                        end
                        local rt = go:GetComponent(typeof(UE.RectTransform))
                        if rt == nil then rt = go:AddComponent(typeof(UE.RectTransform)) end
                        rt.sizeDelta = UE.Vector2(854, 480)
                        rt.pivot = UE.Vector2(0.5, 0.5)
                        go.transform.localScale = UE.Vector3(0.0046, 0.0046, 0.0046)

                        -- Subtle outer hologram glow backing
                        local backGo = makeRect(go, "GlowFrame", 0, 0, 1, 1, 0, 0, 16, 16, UE.Color(0.18, 0.72, 0.96, 0.45))
                        pcall(function() backGo:GetComponent(typeof(UI.Image)).raycastTarget = false end)

                        -- Main RawImage displaying generated guide texture
                        local imgGo = UE.GameObject("GuideRawImage")
                        imgGo.transform:SetParent(go.transform, false)
                        local imgRt = imgGo:AddComponent(typeof(UE.RectTransform))
                        imgRt.anchorMin = UE.Vector2(0, 0)
                        imgRt.anchorMax = UE.Vector2(1, 1)
                        imgRt.offsetMin = UE.Vector2(0, 0)
                        imgRt.offsetMax = UE.Vector2(0, 0)
                        local raw = imgGo:AddComponent(typeof(UI.RawImage))
                        raw.color = UE.Color(1, 1, 1, 0.98)
                        raw.raycastTarget = false

                        tk.ui.guideRoot3d = go
                        tk.ui.guideRaw3d = raw
                        applyGuideTextureToUi()
                        go:SetActive(false)
                        logTk("ensureGuideBoard3d created attachedToC3d=" .. tostring(attachedToC3d))
                        return go
                    end

                    function tk.spawnGuideBoard(x, y, z, scale)
                        local go = ensureGuideBoard3d()
                        local s = math.max(0.3, math.min(3.0, scale or 1.0))
                        st.guideScale = s
                        st.guideBasePos = UE.Vector3(x, y, z)
                        st.guideVisible = true
                        local u = 0.0046 * s
                        go.transform.localScale = UE.Vector3(u, u, u)
                        go.transform.position = st.guideBasePos
                        applyGuideTextureToUi()
                        go:SetActive(true)
                        logTk(string.format("guideBoard3D ON pos=(%.2f,%.2f,%.2f) scale=%.2f", x, y, z, s))
                    end

                    function tk.spawnGuideBoardInFront(scale)
                        local px, py, pz = 0.1, 2.3, -1.4
                        local okPos = pcall(function()
                            local tr = findPlayerAvatar()
                            local mc = getMainCamera()
                            if isObjAlive(tr) and isObjAlive(mc) then
                                -- Place directly in view behind/beside avatar along camera forward so it is immediately visible!
                                local p = tr.position
                                local fwd = mc.transform.forward
                                fwd = UE.Vector3(fwd.x, 0, fwd.z)
                                if fwd.sqrMagnitude > 0.0001 then fwd = fwd.normalized else fwd = UE.Vector3(0, 0, 1) end
                                local target = p + fwd * 3.8
                                px, py, pz = target.x, p.y + 2.25, target.z
                            elseif isObjAlive(mc) then
                                local p = mc.transform.position
                                local fwd = mc.transform.forward
                                local target = p + fwd * 5.2
                                px, py, pz = target.x, target.y + 0.3, target.z
                            end
                        end)
                        if okPos then
                            tk.spawnGuideBoard(px, py, pz, scale or 1.0)
                        end
                    end

                    function tk.hideGuideBoard()
                        st.guideVisible = false
                        if isObjAlive(tk.ui.guideRoot3d) then tk.ui.guideRoot3d:SetActive(false) end
                    end

                    local function ensureGuideScreen2d()
                        if isObjAlive(tk.ui.guideScreenRoot) then return tk.ui.guideScreenRoot end
                        local cv = ensureCanvas()
                        local root = makeRect(cv, "BASSAPS_GuideScreen2D", 0.5, 0.5, 0.5, 0.5, 0, 0, 1120, 650, UE.Color(0.03, 0.06, 0.12, 0.94))
                        local imgGo = UE.GameObject("Guide2DRaw")
                        imgGo.transform:SetParent(root.transform, false)
                        local imgRt = imgGo:AddComponent(typeof(UE.RectTransform))
                        imgRt.anchorMin = UE.Vector2(0.5, 0.5)
                        imgRt.anchorMax = UE.Vector2(0.5, 0.5)
                        imgRt.sizeDelta = UE.Vector2(1072, 603)
                        imgRt.anchoredPosition = UE.Vector2(0, 10)
                        local raw = imgGo:AddComponent(typeof(UI.RawImage))
                        raw.color = UE.Color(1, 1, 1, 1)
                        raw.raycastTarget = false
                        makeButton(root, "閉じる", 996, 610, 110, 32, UE.Color(0.55, 0.18, 0.28, 0.95), function()
                            tk.setGuideScreen(false)
                        end)
                        tk.ui.guideScreenRoot = root
                        tk.ui.guideRaw2d = raw
                        applyGuideTextureToUi()
                        root:SetActive(false)
                        return root
                    end

                    function tk.setGuideScreen(open)
                        local root = ensureGuideScreen2d()
                        st.guideScreenOpen = open == true
                        applyGuideTextureToUi()
                        root.transform:SetAsLastSibling()
                        root:SetActive(st.guideScreenOpen)
                        if st.guideScreenOpen then
                            pcall(function()
                                st.prevCursorVis = UE.Cursor.visible
                                st.prevCursorLock = UE.Cursor.lockState
                                UE.Cursor.visible = true
                                UE.Cursor.lockState = UE.CursorLockMode.None
                            end)
                        elseif not st.panelOpen then
                            pcall(function()
                                if st.prevCursorLock ~= nil then UE.Cursor.lockState = st.prevCursorLock end
                                if st.prevCursorVis ~= nil then UE.Cursor.visible = st.prevCursorVis end
                            end)
                        end
                    end

                    local function tickGuideBoard(dt)
                        if not st.guideVisible then return end
                        if not isObjAlive(tk.ui.guideRoot3d) or st.guideBasePos == nil then return end
                        pcall(function()
                            st.guidePhase = (st.guidePhase or 0) + dt
                            local bob = math.sin(st.guidePhase * 1.6) * 0.06
                            local pos = UE.Vector3(st.guideBasePos.x, st.guideBasePos.y + bob, st.guideBasePos.z)
                            local tr = tk.ui.guideRoot3d.transform
                            tr.position = pos
                            local mc = getMainCamera()
                            if isObjAlive(mc) then
                                if isObjAlive(tk.ui.guideCanvas3d) and tk.ui.guideCanvas3d.worldCamera ~= mc then
                                    tk.ui.guideCanvas3d.worldCamera = mc
                                end
                                local cp = mc.transform.position
                                tr:LookAt(UE.Vector3(cp.x, pos.y, cp.z))
                                tr:Rotate(0, 180, 0)
                            end
                        end)
                    end

                    function tk.resetAll()
                        tk.setFps(nil)
                        tk.setSpeed(nil)
                        tk.setFreecam(false)
                        tk.setFov(nil)
                        tk.setDitherDisabled(false)
                        tk.setPerfHud(false)
                        tk.setScale(nil)
                        tk.setMoveSpeed(nil)
                        tk.setCinema(false, nil)
                        tk.setGuideScreen(false)
                        tk.clearAnnouncement()
                        local sMod = rawget(_G, "__BASSAPS_STUDIO")
                        if sMod ~= nil and sMod.resetAll ~= nil then pcall(sMod.resetAll) end
                        pcall(function()
                            local fn = rawget(_G, "__BASSAPS_SET_UI")
                            if fn ~= nil and rawget(_G, "__BASSAPS_UI_HIDDEN") == true then
                                fn(false, false, false)
                            end
                        end)
                        tk.refreshPanelStatus()
                    end

                    -- Per-frame unscaled tick called from _G.__BASSAPS_TICK
                    _G.__BASSAPS_TOOLKIT_TICK = function(fc)
                        local dt = 0.016
                        pcall(function()
                            local udt = UE.Time.unscaledDeltaTime
                            if udt ~= nil and udt > 0.0001 and udt < 0.25 then
                                dt = udt
                            end
                        end)
                        if dt > 0.0001 then
                            st.fpsSmooth = st.fpsSmooth * 0.90 + (1.0 / dt) * 0.10
                        end

                        -- Function hotkeys (work even while timeScale == 0 or right after chat!)
                        if keyDown(UE.KeyCode.F7, "f7") then
                            tk.togglePause()
                            if st.panelOpen then tk.refreshPanelStatus() end
                        end
                        if keyDown(UE.KeyCode.F8, "f8") then
                            tk.toggleFreecam()
                            if st.panelOpen then tk.refreshPanelStatus() end
                        end
                        if keyDown(UE.KeyCode.F9, "f9") then
                            tk.setPanel(not st.panelOpen)
                        end

                        -- Maintain timeScale when user explicitly set a speed / freeze
                        if st.speed ~= nil then
                            pcall(function()
                                if math.abs((UE.Time.timeScale or 1.0) - st.speed) > 0.001 then
                                    UE.Time.timeScale = st.speed
                                end
                            end)
                            if (fc % 15) == 0 then
                                applyNativeSpeed(st.speed)
                            end
                        end

                        -- Maintain FOV
                        if st.fov ~= nil then
                            pcall(function()
                                local mc = getMainCamera()
                                if isObjAlive(mc) and math.abs((mc.fieldOfView or 60) - st.fov) > 0.05 then
                                    if st.origFov == nil then st.origFov = mc.fieldOfView end
                                    mc.fieldOfView = st.fov
                                end
                            end)
                        end

                        -- Keep cursor unlocked while panel is open
                        if st.panelOpen and (fc % 10) == 0 then
                            pcall(function()
                                UE.Cursor.visible = true
                                UE.Cursor.lockState = UE.CursorLockMode.None
                            end)
                        end

                        -- Maintain FPS target periodically across scene loads
                        if st.fpsTarget ~= nil and (fc % 30) == 0 then
                            tk.applyFpsNow()
                        end

                        -- Maintain close-up dither disable
                        if st.ditherOff and (fc % 5) == 0 then
                            applyDitherDisable()
                        end

                        -- Maintain character scale across character/scene switches
                        if st.scale ~= nil and (fc % 15) == 0 then
                            applyScaleNow()
                        end

                        -- Per-frame active systems
                        tickFreecam(dt)
                        tickMoveSpeed(dt)
                        updatePerfHud(dt)
                        tickAnnouncement(dt)
                        tickGuideBoard(dt)
                        local sTick = rawget(_G, "__BASSAPS_STUDIO_TICK")
                        if sTick ~= nil then pcall(sTick, fc, dt) end
                        applyCameraOverridesBeforeRender()
                    end

                    -- Dedicated onBeforeRender hook (runs AFTER LateUpdate / CinemachineBrain, right before rendering!)
                    if not rawget(_G, "__BASSAPS_CAMERA_RENDER_HOOKED") then
                        local camTrampoline = function()
                            local fn = rawget(_G, "__BASSAPS_BEFORE_RENDER")
                            if fn ~= nil then pcall(fn) end
                            local sBr = rawget(_G, "__BASSAPS_STUDIO_BEFORE_RENDER")
                            if sBr ~= nil then pcall(sBr) end
                        end
                        local okR = pcall(function() UE.Application.onBeforeRender('+', camTrampoline) end)
                        if not okR then
                            okR = pcall(function() UE.Application.add_onBeforeRender(camTrampoline) end)
                        end
                        if okR then _G.__BASSAPS_CAMERA_RENDER_HOOKED = true end
                    end
                    logTk("toolkit UI Part2 ready")
                end)
                """;
    }
}
