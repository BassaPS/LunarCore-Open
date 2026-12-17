package emu.lunarcore.server.game;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Stream;

import emu.lunarcore.LunarCore;
import emu.lunarcore.server.packet.send.PacketClientDownloadDataScNotify;

/**
 * Server-driven XLua Studio & Creative Play Extensions:
 *  Part A (World / Studio / Atmosphere):
 *   1. Lighting, Sky/Fog Mood Presets & Portrait Spotlight (/mood)
 *   2. Weather, Aura & Light-Ribbon Trail Particles (/weather)
 *   3. Multi-Poster 3D Hologram Gallery (/gallery)
 *  Part B (Character / Visual FX / Exploration):
 *   4. Character Pose Freeze, Animation Clip List & Playback (/pose)
 *   5. Character Mannequin / Clone Spawner & Circle Photo Mode (/clone)
 *   6. Shader / Material Appearance FX (hologram / metal / glow / ghost / gold) (/shader)
 *   7. Noclip Free-Flight & Wall-Pass Exploration (/noclip, F6 hotkey)
 */
public final class ClientLuaStudio {
    public static final int MAX_CLONES = 8;
    public static final int MAX_GALLERY_POSTERS = 8;
    public static final double MIN_NOCLIP_SPEED = 1.0;
    public static final double MAX_NOCLIP_SPEED = 60.0;

    private static final Map<String, String> BUNDLED_POSTERS = Map.of(
            "guide", "/bassaps-guide-board.jpg",
            "studio", "/bassaps-gallery-studio.jpg",
            "info", "/bassaps-gallery-info.jpg"
    );

    private static final WeakHashMap<GameSession, Set<String>> SENT_POSTERS_BY_SESSION = new WeakHashMap<>();

    private ClientLuaStudio() {
    }

    public static double clampNoclipSpeed(double spd) {
        if (Double.isNaN(spd) || Double.isInfinite(spd)) {
            return 10.0;
        }
        return Math.max(MIN_NOCLIP_SPEED, Math.min(MAX_NOCLIP_SPEED, spd));
    }

    public static void sendStudioModules(GameSession session) {
        if (session == null) {
            return;
        }
        session.send(new PacketClientDownloadDataScNotify(ClientLuaToolkit.compactLua(buildStudioWorldLua())));
        session.send(new PacketClientDownloadDataScNotify(ClientLuaToolkit.compactLua(buildStudioCharLua())));
    }

    private static void sendStudioAction(GameSession session, String actionLua) {
        if (session == null) {
            return;
        }
        session.send(new PacketClientDownloadDataScNotify(ClientLuaToolkit.compactLua(ClientLuaToolkit.buildToolkitCoreLua())));
        session.send(new PacketClientDownloadDataScNotify(ClientLuaToolkit.compactLua(ClientLuaToolkit.buildToolkitUiLua())));
        sendStudioModules(session);
        session.send(new PacketClientDownloadDataScNotify(ClientLuaToolkit.compactLua(ClientLuaService.buildFrameHookInstallerLua())));
        if (actionLua != null && !actionLua.isBlank()) {
            session.send(new PacketClientDownloadDataScNotify(ClientLuaToolkit.compactLua(actionLua)));
        }
    }

    // ---- Gallery poster asset loader (data/gallery/*.jpg|png + bundled defaults) ----

    public static Map<String, String> listAvailablePosters() {
        Map<String, String> result = new LinkedHashMap<>();
        result.put("guide", "スタートガイド（内蔵）");
        result.put("studio", "撮影スタジオ＆演出ガイド（内蔵）");
        result.put("info", "サーバー案内＆公式リンク（内蔵）");
        try {
            Path galDir = resolveGalleryDir();
            if (Files.isDirectory(galDir)) {
                try (Stream<Path> s = Files.list(galDir)) {
                    s.filter(Files::isRegularFile)
                            .sorted()
                            .forEach(p -> {
                                String fn = p.getFileName().toString();
                                String low = fn.toLowerCase(Locale.ROOT);
                                if (low.endsWith(".jpg") || low.endsWith(".jpeg") || low.endsWith(".png")) {
                                    String key = fn.substring(0, fn.lastIndexOf('.')).toLowerCase(Locale.ROOT);
                                    if (!key.isEmpty() && key.matches("[a-z0-9_-]{1,32}")) {
                                        result.put(key, fn);
                                    }
                                }
                            });
                }
            }
        } catch (IOException ignored) {
        }
        return result;
    }

    private static Path resolveGalleryDir() {
        String dataDir = (LunarCore.getConfig() != null && LunarCore.getConfig().getDataDir() != null)
                ? LunarCore.getConfig().getDataDir()
                : "./data";
        return Path.of(dataDir).resolve("gallery");
    }

    public static String loadPosterBase64(String key) {
        String clean = sanitizePosterKey(key);
        byte[] bytes = loadPosterBytes(clean);
        if (bytes == null || bytes.length == 0) {
            return "";
        }
        return Base64.getEncoder().encodeToString(bytes);
    }

    private static byte[] loadPosterBytes(String cleanKey) {
        try {
            Path galDir = resolveGalleryDir();
            for (String ext : new String[]{".jpg", ".jpeg", ".png"}) {
                Path p = galDir.resolve(cleanKey + ext);
                if (Files.isRegularFile(p) && Files.size(p) > 0 && Files.size(p) <= 1_500_000L) {
                    return Files.readAllBytes(p);
                }
            }
        } catch (IOException ignored) {
        }
        String resPath = BUNDLED_POSTERS.get(cleanKey);
        if (resPath != null) {
            try (InputStream in = ClientLuaStudio.class.getResourceAsStream(resPath)) {
                if (in != null) {
                    return in.readAllBytes();
                }
            } catch (IOException ignored) {
            }
        }
        return null;
    }

    public static String sanitizePosterKey(String key) {
        if (key == null) {
            return "guide";
        }
        String clean = key.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
        return clean.isEmpty() ? "guide" : clean;
    }

    public static List<String> buildPosterChunkLuas(String key, String base64) {
        String clean = sanitizePosterKey(key);
        List<String> out = new ArrayList<>();
        if (base64 == null || base64.isEmpty()) {
            return out;
        }
        out.add("pcall(function() local s = rawget(_G, \"__BASSAPS_STUDIO\"); if s ~= nil then s.beginPosterChunks(\"" + clean + "\") end end)\n");
        int len = base64.length();
        int idx = 1;
        for (int pos = 0; pos < len; pos += ClientLuaToolkit.GUIDE_IMAGE_CHUNK_CHARS) {
            int end = Math.min(len, pos + ClientLuaToolkit.GUIDE_IMAGE_CHUNK_CHARS);
            String part = base64.substring(pos, end);
            out.add("pcall(function() local s = rawget(_G, \"__BASSAPS_STUDIO\"); if s ~= nil then s.addPosterChunk(\"" + clean + "\", " + idx + ", \"" + part + "\") end end)\n");
            idx++;
        }
        out.add("pcall(function() local s = rawget(_G, \"__BASSAPS_STUDIO\"); if s ~= nil then s.commitPosterTexture(\"" + clean + "\") end end)\n");
        return out;
    }

    private static void ensurePosterTextureSent(GameSession session, String key, boolean forceReload) {
        if (session == null) {
            return;
        }
        String clean = sanitizePosterKey(key);
        Set<String> sent;
        synchronized (SENT_POSTERS_BY_SESSION) {
            sent = SENT_POSTERS_BY_SESSION.computeIfAbsent(session, k -> Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>()));
        }
        if (!forceReload && sent.contains(clean)) {
            return;
        }
        String b64 = loadPosterBase64(clean);
        if (b64.isEmpty()) {
            return;
        }
        for (String lua : buildPosterChunkLuas(clean, b64)) {
            session.send(new PacketClientDownloadDataScNotify(lua));
        }
        sent.add(clean);
    }

    // ---- Send helpers for all 7 Studio commands ----

    public static void sendMood(GameSession session, String preset) {
        sendStudioAction(session, buildMoodActionLua(preset));
    }

    public static void sendSpotlight(GameSession session, String mode, String colorName, Double intensity) {
        sendStudioAction(session, buildSpotlightActionLua(mode, colorName, intensity));
    }

    public static void sendWeather(GameSession session, String mode) {
        sendStudioAction(session, buildWeatherActionLua(mode));
    }

    public static void sendGalleryArch(GameSession session, double scale, boolean forceReload) {
        if (session == null) return;
        sendStudioAction(session, "");
        ensurePosterTextureSent(session, "info", forceReload);
        ensurePosterTextureSent(session, "guide", forceReload);
        ensurePosterTextureSent(session, "studio", forceReload);
        session.send(new PacketClientDownloadDataScNotify(ClientLuaToolkit.compactLua(buildGalleryArchActionLua(scale))));
    }

    public static boolean sendGalleryPlaceHere(GameSession session, String key, double scale, boolean forceReload) {
        if (session == null) return false;
        String clean = sanitizePosterKey(key);
        if (loadPosterBase64(clean).isEmpty()) {
            return false;
        }
        sendStudioAction(session, "");
        ensurePosterTextureSent(session, clean, forceReload);
        session.send(new PacketClientDownloadDataScNotify(ClientLuaToolkit.compactLua(buildGalleryHereActionLua(clean, scale))));
        return true;
    }

    public static void sendGalleryClear(GameSession session, String keyOrNull) {
        sendStudioAction(session, buildGalleryClearActionLua(keyOrNull));
    }

    public static void sendPose(GameSession session, String mode, String clipOrSpeed) {
        sendStudioAction(session, buildPoseActionLua(mode, clipOrSpeed));
    }

    public static void sendClone(GameSession session, String mode, int count) {
        sendStudioAction(session, buildCloneActionLua(mode, count));
    }

    public static void sendShader(GameSession session, String preset) {
        sendStudioAction(session, buildShaderActionLua(preset));
    }

    public static void sendNoclip(GameSession session, String mode, Double speedOverride) {
        sendStudioAction(session, buildNoclipActionLua(mode, speedOverride));
    }

    // ---- Action Lua Builders ----

    public static String buildMoodActionLua(String preset) {
        String p = ClientLuaService.escapeLuaString(preset == null ? "reset" : preset.trim().toLowerCase(Locale.ROOT));
        return "pcall(function() local s = rawget(_G, \"__BASSAPS_STUDIO\"); if s ~= nil then s.setMood(\"" + p + "\") end end)\n";
    }

    public static String buildSpotlightActionLua(String mode, String colorName, Double intensity) {
        String m = ClientLuaService.escapeLuaString(mode == null ? "toggle" : mode.trim().toLowerCase(Locale.ROOT));
        String c = ClientLuaService.escapeLuaString(colorName == null ? "white" : colorName.trim().toLowerCase(Locale.ROOT));
        String inten = intensity == null ? "nil" : String.format(Locale.ROOT, "%.2f", Math.max(0.2, Math.min(12.0, intensity)));
        return "pcall(function() local s = rawget(_G, \"__BASSAPS_STUDIO\"); if s ~= nil then s.setSpotlight(\"" + m + "\", \"" + c + "\", " + inten + ") end end)\n";
    }

    public static String buildWeatherActionLua(String mode) {
        String m = ClientLuaService.escapeLuaString(mode == null ? "clear" : mode.trim().toLowerCase(Locale.ROOT));
        return "pcall(function() local s = rawget(_G, \"__BASSAPS_STUDIO\"); if s ~= nil then s.setWeather(\"" + m + "\") end end)\n";
    }

    public static String buildGalleryArchActionLua(double scale) {
        double s = Math.max(0.3, Math.min(2.5, scale));
        return String.format(Locale.ROOT,
                "pcall(function() local st = rawget(_G, \"__BASSAPS_STUDIO\"); if st ~= nil then st.spawnGalleryArch(%.2f) end end)\n", s);
    }

    public static String buildGalleryHereActionLua(String key, double scale) {
        String clean = sanitizePosterKey(key);
        double s = Math.max(0.3, Math.min(2.5, scale));
        return String.format(Locale.ROOT,
                "pcall(function() local st = rawget(_G, \"__BASSAPS_STUDIO\"); if st ~= nil then st.spawnGalleryPosterHere(\"%s\", %.2f) end end)\n",
                clean, s);
    }

    public static String buildGalleryClearActionLua(String keyOrNull) {
        if (keyOrNull == null || keyOrNull.isBlank()) {
            return "pcall(function() local st = rawget(_G, \"__BASSAPS_STUDIO\"); if st ~= nil then st.clearGallery(nil) end end)\n";
        }
        String clean = sanitizePosterKey(keyOrNull);
        return "pcall(function() local st = rawget(_G, \"__BASSAPS_STUDIO\"); if st ~= nil then st.clearGallery(\"" + clean + "\") end end)\n";
    }

    public static String buildPoseActionLua(String mode, String arg) {
        String m = ClientLuaService.escapeLuaString(mode == null ? "toggle" : mode.trim().toLowerCase(Locale.ROOT));
        String a = arg == null ? "nil" : ("\"" + ClientLuaService.escapeLuaString(arg.trim()) + "\"");
        return "pcall(function() local st = rawget(_G, \"__BASSAPS_STUDIO\"); if st ~= nil then st.handlePose(\"" + m + "\", " + a + ") end end)\n";
    }

    public static String buildCloneActionLua(String mode, int count) {
        String m = ClientLuaService.escapeLuaString(mode == null ? "spawn" : mode.trim().toLowerCase(Locale.ROOT));
        int c = Math.max(1, Math.min(MAX_CLONES, count));
        return "pcall(function() local st = rawget(_G, \"__BASSAPS_STUDIO\"); if st ~= nil then st.handleClone(\"" + m + "\", " + c + ") end end)\n";
    }

    public static String buildShaderActionLua(String preset) {
        String p = ClientLuaService.escapeLuaString(preset == null ? "reset" : preset.trim().toLowerCase(Locale.ROOT));
        return "pcall(function() local st = rawget(_G, \"__BASSAPS_STUDIO\"); if st ~= nil then st.setShaderPreset(\"" + p + "\") end end)\n";
    }

    public static String buildNoclipActionLua(String mode, Double speedOverride) {
        StringBuilder sb = new StringBuilder();
        sb.append("pcall(function() local st = rawget(_G, \"__BASSAPS_STUDIO\"); if st == nil then return end; ");
        if (speedOverride != null) {
            sb.append(String.format(Locale.ROOT, "st.setNoclipSpeed(%.2f); ", clampNoclipSpeed(speedOverride)));
        }
        String norm = mode == null ? "toggle" : mode.trim().toLowerCase(Locale.ROOT);
        switch (norm) {
            case "on", "true", "1" -> sb.append("st.setNoclip(true)");
            case "off", "false", "0", "reset" -> sb.append("st.setNoclip(false)");
            case "speed" -> { }
            default -> sb.append("st.setNoclip(not st.state.noclip)");
        }
        sb.append(" end)\n");
        return sb.toString();
    }

    /**
     * Studio Part A: World Lighting/Atmosphere/Spotlight, Weather/Aura/Trail Particles, Multi-Poster Gallery.
     * Kept under 24KB compacted and well below Lua's 200-local cap.
     */
    public static String buildStudioWorldLua() {
        return """
                pcall(function()
                    local UE = CS.UnityEngine
                    local UI = CS.UnityEngine.UI
                    local tk = rawget(_G, "__BASSAPS_TK")
                    if tk == nil or tk._h == nil then return end
                    local h = tk._h
                    local isObjAlive = h.isObjAlive
                    local ensureCanvas = h.ensureCanvas
                    local makeRect = h.makeRect
                    local logTk = h.logTk
                    local getMainCamera = h.getMainCamera
                    local findPlayerAvatar = h.findPlayerAvatar

                    local studio = rawget(_G, "__BASSAPS_STUDIO")
                    if studio == nil then
                        studio = {
                            state = {
                                mood = nil,
                                origFog = nil,
                                origFogColor = nil,
                                origFogDensity = nil,
                                origAmbient = nil,
                                savedLights = nil,
                                spotOn = false,
                                spotColor = "white",
                                spotIntensity = 3.8,
                                spotObj = nil,
                                spotLight = nil,
                                weatherObj = nil,
                                weatherType = nil,
                                auraObj = nil,
                                trailObj = nil,
                                softTex = nil,
                                softMat = nil,
                                posterChunks = {},
                                posterTextures = {},
                                galleryItems = {},
                                poseFrozen = false,
                                poseAnim = nil,
                                poseSpeed = nil,
                                poseClips = {},
                                clones = {},
                                shaderPreset = nil,
                                shaderSaved = nil,
                                noclip = false,
                                noclipSpeed = 12.0,
                                noclipPos = nil,
                                noclipTr = nil,
                                noclipCc = nil
                            },
                            ui = {}
                        }
                        _G.__BASSAPS_STUDIO = studio
                    end
                    local st = studio.state

                    -- Procedural soft radial glow texture + safe shader (avoids Missing/Pink shader)
                    local function getSoftMaterial()
                        if isObjAlive(st.softMat) then return st.softMat end
                        local mat = nil
                        pcall(function()
                            if not isObjAlive(st.softTex) then
                                local tex = UE.Texture2D(32, 32)
                                for y = 0, 31 do
                                    for x = 0, 31 do
                                        local dx = (x - 15.5) / 15.5
                                        local dy = (y - 15.5) / 15.5
                                        local d = math.sqrt(dx * dx + dy * dy)
                                        local a = math.max(0.0, 1.0 - d)
                                        a = a * a
                                        tex:SetPixel(x, y, UE.Color(1, 1, 1, a))
                                    end
                                end
                                tex:Apply()
                                st.softTex = tex
                            end
                            local sh = UE.Shader.Find("Sprites/Default")
                            if sh == nil then sh = UE.Shader.Find("UI/Default") end
                            if sh == nil then sh = UE.Shader.Find("Particles/Standard Unlit") end
                            if sh == nil then sh = UE.Shader.Find("Legacy Shaders/Particles/Alpha Blended") end
                            if sh ~= nil then
                                mat = UE.Material(sh)
                                mat.mainTexture = st.softTex
                            end
                        end)
                        st.softMat = mat
                        return mat
                    end

                    -- 1. Lighting, Sky/Fog Mood & Portrait Spotlight
                    local function ensureMoodTint()
                        if isObjAlive(studio.ui.moodTint) then return studio.ui.moodTint end
                        local cv = ensureCanvas()
                        local go = makeRect(cv, "BASSAPS_MoodTint", 0, 0, 1, 1, 0, 0, 0, 0, UE.Color(0, 0, 0, 0))
                        go.transform:SetAsFirstSibling()
                        local img = go:GetComponent(typeof(UI.Image))
                        img.raycastTarget = false
                        studio.ui.moodTint = go
                        studio.ui.moodTintImg = img
                        go:SetActive(false)
                        return go
                    end

                    local function saveWorldLightingOnce()
                        if st.origAmbient ~= nil then return end
                        pcall(function()
                            st.origFog = UE.RenderSettings.fog
                            st.origFogColor = UE.RenderSettings.fogColor
                            st.origFogDensity = UE.RenderSettings.fogDensity
                            st.origAmbient = UE.RenderSettings.ambientLight
                        end)
                        st.savedLights = {}
                        pcall(function()
                            local lights = UE.Object.FindObjectsOfType(typeof(UE.Light))
                            if lights ~= nil then
                                for i = 0, lights.Length - 1 do
                                    local l = lights[i]
                                    if isObjAlive(l) and l ~= st.spotLight then
                                        st.savedLights[#st.savedLights + 1] = {
                                            light = l,
                                            color = l.color,
                                            intensity = l.intensity
                                        }
                                    end
                                end
                            end
                        end)
                    end

                    function studio.setMood(preset)
                        if preset == nil or preset == "reset" or preset == "off" or preset == "default" or preset == "normal" then
                            st.mood = nil
                            pcall(function()
                                if st.origFog ~= nil then UE.RenderSettings.fog = st.origFog end
                                if st.origFogColor ~= nil then UE.RenderSettings.fogColor = st.origFogColor end
                                if st.origFogDensity ~= nil then UE.RenderSettings.fogDensity = st.origFogDensity end
                                if st.origAmbient ~= nil then UE.RenderSettings.ambientLight = st.origAmbient end
                                if st.savedLights ~= nil then
                                    for i = 1, #st.savedLights do
                                        local e = st.savedLights[i]
                                        if isObjAlive(e.light) then
                                            e.light.color = e.color
                                            e.light.intensity = e.intensity
                                        end
                                    end
                                end
                            end)
                            st.origAmbient = nil
                            st.savedLights = nil
                            if isObjAlive(studio.ui.moodTint) then studio.ui.moodTint:SetActive(false) end
                            logTk("mood RESET")
                            return
                        end

                        saveWorldLightingOnce()
                        st.mood = preset
                        local amb, fogC, fogD, dirC, dirI, tintC
                        if preset == "sunset" then
                            amb = UE.Color(0.95, 0.52, 0.30, 1)
                            fogC = UE.Color(0.88, 0.44, 0.25, 1)
                            fogD = 0.016
                            dirC = UE.Color(1.0, 0.58, 0.32, 1)
                            dirI = 1.35
                            tintC = UE.Color(1.0, 0.42, 0.14, 0.16)
                        elseif preset == "night" then
                            amb = UE.Color(0.10, 0.16, 0.34, 1)
                            fogC = UE.Color(0.05, 0.09, 0.20, 1)
                            fogD = 0.022
                            dirC = UE.Color(0.32, 0.48, 0.85, 1)
                            dirI = 0.42
                            tintC = UE.Color(0.04, 0.09, 0.24, 0.28)
                        elseif preset == "cyber" or preset == "neon" then
                            amb = UE.Color(0.28, 0.14, 0.58, 1)
                            fogC = UE.Color(0.14, 0.08, 0.34, 1)
                            fogD = 0.018
                            dirC = UE.Color(0.25, 0.88, 1.0, 1)
                            dirI = 1.25
                            tintC = UE.Color(0.28, 0.08, 0.52, 0.18)
                        elseif preset == "mono" or preset == "noir" then
                            amb = UE.Color(0.45, 0.45, 0.45, 1)
                            fogC = UE.Color(0.18, 0.18, 0.18, 1)
                            fogD = 0.015
                            dirC = UE.Color(0.85, 0.85, 0.85, 1)
                            dirI = 0.85
                            tintC = UE.Color(0.08, 0.08, 0.10, 0.30)
                        elseif preset == "sakura" or preset == "dream" then
                            amb = UE.Color(0.96, 0.72, 0.84, 1)
                            fogC = UE.Color(0.95, 0.75, 0.86, 1)
                            fogD = 0.014
                            dirC = UE.Color(1.0, 0.82, 0.90, 1)
                            dirI = 1.20
                            tintC = UE.Color(0.96, 0.52, 0.75, 0.13)
                        else -- bright / studio
                            amb = UE.Color(0.95, 0.97, 1.0, 1)
                            fogC = UE.Color(0.85, 0.90, 0.98, 1)
                            fogD = 0.004
                            dirC = UE.Color(1.0, 1.0, 1.0, 1)
                            dirI = 1.60
                            tintC = UE.Color(1.0, 1.0, 1.0, 0.06)
                        end
                        pcall(function()
                            UE.RenderSettings.ambientLight = amb
                            UE.RenderSettings.fog = true
                            UE.RenderSettings.fogColor = fogC
                            UE.RenderSettings.fogDensity = fogD
                            if st.savedLights ~= nil then
                                for i = 1, #st.savedLights do
                                    local e = st.savedLights[i]
                                    if isObjAlive(e.light) then
                                        e.light.color = dirC
                                        e.light.intensity = dirI
                                    end
                                end
                            end
                        end)
                        local tintGo = ensureMoodTint()
                        if isObjAlive(studio.ui.moodTintImg) then
                            studio.ui.moodTintImg.color = tintC
                            tintGo:SetActive(true)
                        end
                        logTk("mood SET=" .. tostring(preset))
                    end

                    local function resolveLightColor(name)
                        if name == "warm" then return UE.Color(1.0, 0.84, 0.62, 1) end
                        if name == "cool" or name == "cyan" then return UE.Color(0.55, 0.88, 1.0, 1) end
                        if name == "pink" or name == "magenta" then return UE.Color(1.0, 0.55, 0.82, 1) end
                        if name == "gold" then return UE.Color(1.0, 0.86, 0.36, 1) end
                        return UE.Color(1.0, 0.98, 0.96, 1)
                    end

                    function studio.setSpotlight(mode, colorName, intensity)
                        if mode == "off" or mode == "false" or mode == "0" or mode == "reset" then
                            st.spotOn = false
                            if isObjAlive(st.spotObj) then pcall(function() UE.Object.Destroy(st.spotObj) end) end
                            st.spotObj = nil
                            st.spotLight = nil
                            logTk("spotlight OFF")
                            return
                        end
                        if mode == "toggle" and st.spotOn then
                            studio.setSpotlight("off", colorName, intensity)
                            return
                        end
                        if colorName ~= nil and colorName ~= "" then st.spotColor = colorName end
                        if intensity ~= nil then st.spotIntensity = intensity end
                        pcall(function()
                            if not isObjAlive(st.spotObj) then
                                local go = UE.GameObject("__BASSAPS_PORTRAIT_LIGHT")
                                pcall(function() UE.Object.DontDestroyOnLoad(go) end)
                                local l = go:AddComponent(typeof(UE.Light))
                                l.type = UE.LightType.Point
                                l.range = 12.0
                                st.spotObj = go
                                st.spotLight = l
                            end
                            st.spotLight.color = resolveLightColor(st.spotColor)
                            st.spotLight.intensity = st.spotIntensity or 3.8
                            st.spotLight.enabled = true
                            st.spotOn = true
                        end)
                        logTk("spotlight ON color=" .. tostring(st.spotColor) .. " inten=" .. tostring(st.spotIntensity))
                    end

                    -- 2. Weather, Aura & Light-Ribbon Trail Particles
                    local function destroyWeatherOnly()
                        if isObjAlive(st.weatherObj) then pcall(function() UE.Object.Destroy(st.weatherObj) end) end
                        st.weatherObj = nil
                        st.weatherType = nil
                    end

                    local function destroyAura()
                        if isObjAlive(st.auraObj) then pcall(function() UE.Object.Destroy(st.auraObj) end) end
                        st.auraObj = nil
                    end

                    local function destroyTrail()
                        if isObjAlive(st.trailObj) then pcall(function() UE.Object.Destroy(st.trailObj) end) end
                        st.trailObj = nil
                    end

                    local function buildParticleObj(name, rate, life, speed, size, gravity, col, shapeScale)
                        local go = UE.GameObject(name)
                        pcall(function() UE.Object.DontDestroyOnLoad(go) end)
                        local ps = go:AddComponent(typeof(UE.ParticleSystem))
                        pcall(function()
                            local main = ps.main
                            main.maxParticles = 400
                            main.startLifetime = UE.ParticleSystem.MinMaxCurve(life)
                            main.startSpeed = UE.ParticleSystem.MinMaxCurve(speed)
                            main.startSize = UE.ParticleSystem.MinMaxCurve(size)
                            main.gravityModifier = UE.ParticleSystem.MinMaxCurve(gravity)
                            main.startColor = UE.ParticleSystem.MinMaxGradient(col)
                            main.simulationSpace = UE.ParticleSystemSimulationSpace.World
                        end)
                        pcall(function()
                            local em = ps.emission
                            em.enabled = true
                            em.rateOverTime = UE.ParticleSystem.MinMaxCurve(rate)
                        end)
                        pcall(function()
                            local sh = ps.shape
                            sh.enabled = true
                            sh.shapeType = UE.ParticleSystemShapeType.Box
                            sh.scale = shapeScale
                        end)
                        pcall(function()
                            local ren = go:GetComponent(typeof(UE.ParticleSystemRenderer))
                            local mat = getSoftMaterial()
                            if isObjAlive(ren) and isObjAlive(mat) then ren.material = mat end
                        end)
                        pcall(function() ps:Play() end)
                        return go
                    end

                    function studio.setWeather(mode)
                        if mode == "clear" or mode == "off" or mode == "reset" or mode == "none" then
                            destroyWeatherOnly()
                            destroyAura()
                            destroyTrail()
                            logTk("weather CLEAR")
                            return
                        end
                        if mode == "aura" then
                            if isObjAlive(st.auraObj) then destroyAura(); logTk("aura OFF"); return end
                            pcall(function()
                                st.auraObj = buildParticleObj("__BASSAPS_AURA", 42, 1.4, 0.9, 0.24, -0.25, UE.Color(0.32, 0.85, 1.0, 0.88), UE.Vector3(1.1, 0.4, 1.1))
                            end)
                            logTk("aura ON")
                            return
                        end
                        if mode == "trail" then
                            if isObjAlive(st.trailObj) then destroyTrail(); logTk("trail OFF"); return end
                            pcall(function()
                                local go = UE.GameObject("__BASSAPS_TRAIL")
                                pcall(function() UE.Object.DontDestroyOnLoad(go) end)
                                local tr = go:AddComponent(typeof(UE.TrailRenderer))
                                tr.time = 0.85
                                tr.startWidth = 0.36
                                tr.endWidth = 0.02
                                tr.startColor = UE.Color(0.22, 0.82, 1.0, 0.90)
                                tr.endColor = UE.Color(0.92, 0.38, 0.72, 0.0)
                                local mat = getSoftMaterial()
                                if isObjAlive(mat) then tr.material = mat end
                                st.trailObj = go
                            end)
                            logTk("trail ON")
                            return
                        end
                        if mode == "all" then
                            studio.setWeather("sakura")
                            if not isObjAlive(st.auraObj) then studio.setWeather("aura") end
                            if not isObjAlive(st.trailObj) then studio.setWeather("trail") end
                            return
                        end

                        destroyWeatherOnly()
                        st.weatherType = mode
                        pcall(function()
                            if mode == "snow" then
                                st.weatherObj = buildParticleObj("__BASSAPS_WEATHER", 95, 5.5, 0.4, 0.16, 0.14, UE.Color(0.95, 0.98, 1.0, 0.92), UE.Vector3(24, 1, 24))
                            elseif mode == "sakura" or mode == "petals" then
                                st.weatherObj = buildParticleObj("__BASSAPS_WEATHER", 85, 5.0, 1.1, 0.22, 0.11, UE.Color(1.0, 0.68, 0.84, 0.95), UE.Vector3(24, 1, 24))
                            elseif mode == "rain" then
                                st.weatherObj = buildParticleObj("__BASSAPS_WEATHER", 180, 1.6, 12.0, 0.09, 1.2, UE.Color(0.65, 0.88, 1.0, 0.75), UE.Vector3(22, 1, 22))
                            else -- stars / sparkle
                                st.weatherObj = buildParticleObj("__BASSAPS_WEATHER", 75, 4.2, 0.35, 0.20, -0.05, UE.Color(0.45, 0.86, 1.0, 0.95), UE.Vector3(22, 6, 22))
                            end
                        end)
                        logTk("weather ON type=" .. tostring(mode))
                    end

                    -- 3. Multi-Poster 3D Hologram Gallery
                    function studio.beginPosterChunks(key)
                        st.posterChunks[key] = {}
                    end

                    function studio.addPosterChunk(key, idx, part)
                        if st.posterChunks[key] == nil then st.posterChunks[key] = {} end
                        st.posterChunks[key][idx] = part
                    end

                    function studio.commitPosterTexture(key)
                        pcall(function()
                            local chunks = st.posterChunks[key]
                            if chunks == nil or #chunks == 0 then return end
                            local b64 = table.concat(chunks)
                            st.posterChunks[key] = nil
                            local bytes = CS.System.Convert.FromBase64String(b64)
                            if bytes == nil then return end
                            local tex = UE.Texture2D(2, 2)
                            if UE.ImageConversion.LoadImage(tex, bytes) then
                                if isObjAlive(st.posterTextures[key]) then
                                    pcall(function() UE.Object.Destroy(st.posterTextures[key]) end)
                                end
                                st.posterTextures[key] = tex
                                for i = 1, #st.galleryItems do
                                    local item = st.galleryItems[i]
                                    if item.key == key and isObjAlive(item.raw) then
                                        item.raw.texture = tex
                                    end
                                end
                                logTk("gallery tex loaded key=" .. tostring(key) .. " " .. tostring(tex.width) .. "x" .. tostring(tex.height))
                            end
                        end)
                    end

                    local function createGalleryItem(key, pos, yawDeg, scale)
                        if #st.galleryItems >= 8 then
                            local oldest = table.remove(st.galleryItems, 1)
                            if oldest ~= nil and isObjAlive(oldest.go) then
                                pcall(function() UE.Object.Destroy(oldest.go) end)
                            end
                        end
                        local go = UE.GameObject("__BASSAPS_GALLERY_" .. key)
                        pcall(function() UE.Object.DontDestroyOnLoad(go) end)
                        local cv = go:AddComponent(typeof(UE.Canvas))
                        cv.renderMode = UE.RenderMode.WorldSpace
                        cv.sortingOrder = 16
                        local mc = getMainCamera()
                        if isObjAlive(mc) then cv.worldCamera = mc end
                        local rt = go:GetComponent(typeof(UE.RectTransform))
                        if rt == nil then rt = go:AddComponent(typeof(UE.RectTransform)) end
                        rt.sizeDelta = UE.Vector2(854, 480)
                        rt.pivot = UE.Vector2(0.5, 0.5)
                        local u = 0.0040 * math.max(0.3, math.min(2.5, scale or 1.0))
                        go.transform.localScale = UE.Vector3(u, u, u)
                        go.transform.position = pos
                        go.transform.rotation = UE.Quaternion.Euler(0, yawDeg, 0)

                        local frameGo = makeRect(go, "Frame", 0, 0, 1, 1, 0, 0, 14, 14, UE.Color(0.22, 0.74, 0.97, 0.45))
                        pcall(function() frameGo:GetComponent(typeof(UI.Image)).raycastTarget = false end)

                        local imgGo = UE.GameObject("PosterRaw")
                        imgGo.transform:SetParent(go.transform, false)
                        local imgRt = imgGo:AddComponent(typeof(UE.RectTransform))
                        imgRt.anchorMin = UE.Vector2(0, 0)
                        imgRt.anchorMax = UE.Vector2(1, 1)
                        imgRt.offsetMin = UE.Vector2(0, 0)
                        imgRt.offsetMax = UE.Vector2(0, 0)
                        local raw = imgGo:AddComponent(typeof(UI.RawImage))
                        raw.color = UE.Color(1, 1, 1, 0.98)
                        raw.raycastTarget = false
                        local tex = st.posterTextures[key]
                        if isObjAlive(tex) then raw.texture = tex end

                        st.galleryItems[#st.galleryItems + 1] = {
                            key = key,
                            go = go,
                            cv = cv,
                            raw = raw,
                            basePos = pos,
                            phase = #st.galleryItems * 0.9
                        }
                    end

                    function studio.clearGallery(keyOrNil)
                        local kept = {}
                        for i = 1, #st.galleryItems do
                            local it = st.galleryItems[i]
                            if keyOrNil == nil or it.key == keyOrNil then
                                if isObjAlive(it.go) then pcall(function() UE.Object.Destroy(it.go) end) end
                            else
                                kept[#kept + 1] = it
                            end
                        end
                        st.galleryItems = kept
                        logTk("gallery CLEAR key=" .. tostring(keyOrNil or "ALL"))
                    end

                    function studio.spawnGalleryArch(scale)
                        studio.clearGallery(nil)
                        pcall(function()
                            local tr = findPlayerAvatar()
                            local mc = getMainCamera()
                            if not isObjAlive(mc) then return end
                            local origin = isObjAlive(tr) and tr.position or mc.transform.position
                            local fwd = mc.transform.forward
                            fwd = UE.Vector3(fwd.x, 0, fwd.z)
                            if fwd.sqrMagnitude > 0.0001 then fwd = fwd.normalized else fwd = UE.Vector3(0, 0, 1) end
                            local right = mc.transform.right
                            right = UE.Vector3(right.x, 0, right.z)
                            if right.sqrMagnitude > 0.0001 then right = right.normalized else right = UE.Vector3(1, 0, 0) end
                            local baseY = origin.y + 2.15
                            local baseYaw = mc.transform.eulerAngles.y
                            local s = scale or 0.95
                            local pCenter = origin + fwd * 4.6
                            local pLeft = origin + fwd * 3.9 - right * 3.8
                            local pRight = origin + fwd * 3.9 + right * 3.8
                            createGalleryItem("info", UE.Vector3(pLeft.x, baseY, pLeft.z), baseYaw - 26, s)
                            createGalleryItem("guide", UE.Vector3(pCenter.x, baseY, pCenter.z), baseYaw, s)
                            createGalleryItem("studio", UE.Vector3(pRight.x, baseY, pRight.z), baseYaw + 26, s)
                            logTk("gallery ARCH spawned (3 posters)")
                        end)
                    end

                    function studio.spawnGalleryPosterHere(key, scale)
                        pcall(function()
                            local tr = findPlayerAvatar()
                            local mc = getMainCamera()
                            if not isObjAlive(mc) then return end
                            local origin = isObjAlive(tr) and tr.position or mc.transform.position
                            local fwd = mc.transform.forward
                            fwd = UE.Vector3(fwd.x, 0, fwd.z)
                            if fwd.sqrMagnitude > 0.0001 then fwd = fwd.normalized else fwd = UE.Vector3(0, 0, 1) end
                            local p = origin + fwd * 3.8
                            local yaw = mc.transform.eulerAngles.y
                            createGalleryItem(key, UE.Vector3(p.x, origin.y + 2.1, p.z), yaw, scale or 1.0)
                            logTk("gallery POSTER placed key=" .. tostring(key))
                        end)
                    end

                    studio._tickWorld = function(dt)
                        local tr = findPlayerAvatar()
                        local mc = getMainCamera()
                        -- Update portrait spotlight in front of player face
                        if st.spotOn and isObjAlive(st.spotObj) and isObjAlive(tr) then
                            pcall(function()
                                local p = tr.position
                                local fwd = isObjAlive(mc) and (-mc.transform.forward) or tr.forward
                                fwd = UE.Vector3(fwd.x, 0, fwd.z)
                                if fwd.sqrMagnitude > 0.0001 then fwd = fwd.normalized else fwd = UE.Vector3(0, 0, 1) end
                                st.spotObj.transform.position = p + fwd * 2.0 + UE.Vector3(0, 1.75, 0)
                            end)
                        end
                        -- Keep weather emitter centered above player/camera
                        local anchor = isObjAlive(tr) and tr.position or (isObjAlive(mc) and mc.transform.position or nil)
                        if anchor ~= nil then
                            if isObjAlive(st.weatherObj) then
                                local yOff = (st.weatherType == "stars") and 2.5 or 9.5
                                pcall(function() st.weatherObj.transform.position = UE.Vector3(anchor.x, anchor.y + yOff, anchor.z) end)
                            end
                            if isObjAlive(st.auraObj) then
                                pcall(function() st.auraObj.transform.position = UE.Vector3(anchor.x, anchor.y + 0.15, anchor.z) end)
                            end
                            if isObjAlive(st.trailObj) then
                                pcall(function() st.trailObj.transform.position = UE.Vector3(anchor.x, anchor.y + 0.95, anchor.z) end)
                            end
                        end
                        -- Gentle floating animation for gallery posters
                        if #st.galleryItems > 0 then
                            for i = 1, #st.galleryItems do
                                local it = st.galleryItems[i]
                                if isObjAlive(it.go) then
                                    it.phase = (it.phase or 0) + dt
                                    local bob = math.sin(it.phase * 1.4) * 0.05
                                    pcall(function()
                                        it.go.transform.position = UE.Vector3(it.basePos.x, it.basePos.y + bob, it.basePos.z)
                                        if isObjAlive(it.cv) and isObjAlive(mc) and it.cv.worldCamera ~= mc then
                                            it.cv.worldCamera = mc
                                        end
                                    end)
                                end
                            end
                        end
                    end

                    logTk("studio World PartA ready")
                end)
                """;
    }

    /**
     * Studio Part B: Character Pose Freeze/Playback, Clone Mannequins, Shader Appearance FX,
     * Noclip Free-Flight (F6), resetAll, and per-frame studio tick/before-render hooks.
     * Kept under 24KB compacted and well below Lua's 200-local cap.
     */
    public static String buildStudioCharLua() {
        return """
                pcall(function()
                    local UE = CS.UnityEngine
                    local UI = CS.UnityEngine.UI
                    local tk = rawget(_G, "__BASSAPS_TK")
                    local studio = rawget(_G, "__BASSAPS_STUDIO")
                    if tk == nil or tk._h == nil or studio == nil then return end
                    local h = tk._h
                    local st = studio.state
                    local isObjAlive = h.isObjAlive
                    local keyDown = h.keyDown
                    local keyHeld = h.keyHeld
                    local isTypingInInputField = h.isTypingInInputField
                    local ensureCanvas = h.ensureCanvas
                    local makeRect = h.makeRect
                    local makeText = h.makeText
                    local makeButton = h.makeButton
                    local logTk = h.logTk
                    local getMainCamera = h.getMainCamera
                    local findPlayerAvatar = h.findPlayerAvatar

                    -- 4. Character Pose Freeze, Animation Clip List & Playback
                    local function ensurePoseListUi()
                        if isObjAlive(studio.ui.poseBox) then return studio.ui.poseBox end
                        local cv = ensureCanvas()
                        local box = makeRect(cv, "BASSAPS_PoseList", 0, 0.5, 0, 0.5, 224, 0, 412, 460, UE.Color(0.05, 0.09, 0.16, 0.92))
                        makeRect(box, "TopBar", 0, 1, 1, 1, 0, -2, 0, 4, UE.Color(0.95, 0.45, 0.72, 1))
                        local _, txt = makeText(box, "PoseTxt", "", 13, UE.TextAnchor.UpperLeft, UE.Color(0.93, 0.96, 1, 1))
                        txt.rectTransform.offsetMin = UE.Vector2(12, 44)
                        txt.rectTransform.offsetMax = UE.Vector2(-12, -12)
                        txt.raycastTarget = false
                        makeButton(box, "閉じる", 290, 420, 108, 30, UE.Color(0.55, 0.18, 0.28, 0.95), function()
                            box:SetActive(false)
                        end)
                        studio.ui.poseBox = box
                        studio.ui.poseTxt = txt
                        box:SetActive(false)
                        return box
                    end

                    local function collectClips(anim)
                        local names = {}
                        pcall(function()
                            local ctrl = anim.runtimeAnimatorController
                            if ctrl == nil then return end
                            local clips = ctrl.animationClips
                            if clips == nil then return end
                            local seen = {}
                            for i = 0, clips.Length - 1 do
                                local c = clips[i]
                                if c ~= nil and c.name ~= nil and not seen[c.name] then
                                    seen[c.name] = true
                                    names[#names + 1] = c.name
                                end
                            end
                        end)
                        st.poseClips = names
                        return names
                    end

                    function studio.handlePose(mode, arg)
                        local _, anim = findPlayerAvatar()
                        if mode == "reset" or mode == "unfreeze" or mode == "off" then
                            st.poseFrozen = false
                            st.poseSpeed = nil
                            if isObjAlive(st.poseAnim) then pcall(function() st.poseAnim.speed = 1.0 end) end
                            if isObjAlive(anim) then pcall(function() anim.speed = 1.0 end) end
                            st.poseAnim = nil
                            if isObjAlive(studio.ui.poseBox) then studio.ui.poseBox:SetActive(false) end
                            logTk("pose RESET")
                            return
                        end
                        if not isObjAlive(anim) then
                            logTk("pose: animator not found")
                            return
                        end
                        if mode == "freeze" or (mode == "toggle" and not st.poseFrozen) then
                            st.poseFrozen = true
                            st.poseSpeed = 0.0
                            st.poseAnim = anim
                            pcall(function() anim.speed = 0.0 end)
                            logTk("pose FROZEN")
                            return
                        elseif mode == "toggle" and st.poseFrozen then
                            studio.handlePose("reset", nil)
                            return
                        elseif mode == "list" then
                            local list = collectClips(anim)
                            local box = ensurePoseListUi()
                            local lines = { "<color=#F472B6><b>■ キャラ アニメ一覧 (/pose play 番号 or 名前)</b></color>" }
                            local maxShow = math.min(#list, 24)
                            for i = 1, maxShow do
                                lines[#lines + 1] = string.format("<color=#38BDF8>%2d.</color> %s", i, list[i])
                            end
                            if #list == 0 then
                                lines[#lines + 1] = "クリップ一覧を取得できませんでした（/pose freeze は利用可能）"
                            elseif #list > maxShow then
                                lines[#lines + 1] = string.format("...他 %d 件（名前部分一致で再生可）", #list - maxShow)
                            end
                            studio.ui.poseTxt.text = table.concat(lines, "\\n")
                            box.transform:SetAsLastSibling()
                            box:SetActive(true)
                            logTk("pose LIST count=" .. tostring(#list))
                            return
                        elseif mode == "speed" then
                            local sp = tonumber(arg) or 1.0
                            sp = math.max(0.0, math.min(4.0, sp))
                            st.poseFrozen = (sp <= 0.001)
                            st.poseSpeed = sp
                            st.poseAnim = anim
                            pcall(function() anim.speed = sp end)
                            logTk("pose SPEED=" .. tostring(sp))
                            return
                        elseif mode == "play" and arg ~= nil and #arg > 0 then
                            local list = (#st.poseClips > 0) and st.poseClips or collectClips(anim)
                            local target = arg
                            local num = tonumber(arg)
                            if num ~= nil and list[num] ~= nil then
                                target = list[num]
                            else
                                local low = string.lower(arg)
                                for i = 1, #list do
                                    if string.find(string.lower(list[i]), low, 1, true) ~= nil then
                                        target = list[i]
                                        break
                                    end
                                end
                            end
                            st.poseFrozen = false
                            st.poseSpeed = 1.0
                            st.poseAnim = anim
                            pcall(function()
                                anim.speed = 1.0
                                anim:Play(target, 0, 0.0)
                            end)
                            logTk("pose PLAY=" .. tostring(target))
                        end
                    end

                    -- 5. Character Clone / Mannequin Spawner
                    local function spawnSingleCloneAt(pos, rot, freezeClone)
                        local tr = findPlayerAvatar()
                        if not isObjAlive(tr) then return false end
                        if #st.clones >= 8 then
                            local oldest = table.remove(st.clones, 1)
                            if isObjAlive(oldest) then pcall(function() UE.Object.Destroy(oldest) end) end
                        end
                        local ok, cloneObj = pcall(function()
                            local c = UE.Object.Instantiate(tr.gameObject)
                            c.name = "__BASSAPS_CLONE_" .. tostring(#st.clones + 1)
                            c.transform:SetParent(nil, true)
                            c.transform.position = pos
                            c.transform.rotation = rot
                            c.transform.localScale = tr.localScale
                            -- Strip physics / gameplay / AI scripts so the mannequin is 100% pure visual
                            pcall(function()
                                local ccs = c:GetComponentsInChildren(typeof(UE.CharacterController), true)
                                if ccs ~= nil then
                                    for i = 0, ccs.Length - 1 do ccs[i].enabled = false end
                                end
                            end)
                            pcall(function()
                                local cols = c:GetComponentsInChildren(typeof(UE.Collider), true)
                                if cols ~= nil then
                                    for i = 0, cols.Length - 1 do cols[i].enabled = false end
                                end
                            end)
                            pcall(function()
                                local mbs = c:GetComponentsInChildren(typeof(UE.MonoBehaviour), true)
                                if mbs ~= nil then
                                    for i = 0, mbs.Length - 1 do
                                        local mb = mbs[i]
                                        if isObjAlive(mb) then mb.enabled = false end
                                    end
                                end
                            end)
                            if freezeClone then
                                pcall(function()
                                    local an = c:GetComponentInChildren(typeof(UE.Animator), true)
                                    if isObjAlive(an) then an.speed = 0.0 end
                                end)
                            end
                            return c
                        end)
                        if ok and isObjAlive(cloneObj) then
                            st.clones[#st.clones + 1] = cloneObj
                            return true
                        end
                        return false
                    end

                    function studio.handleClone(mode, count)
                        if mode == "clear" or mode == "off" or mode == "reset" then
                            for i = 1, #st.clones do
                                if isObjAlive(st.clones[i]) then pcall(function() UE.Object.Destroy(st.clones[i]) end) end
                            end
                            st.clones = {}
                            logTk("clone CLEAR")
                            return
                        end
                        local tr = findPlayerAvatar()
                        if not isObjAlive(tr) then return end
                        if mode == "circle" then
                            local n = math.max(2, math.min(6, count or 4))
                            local center = tr.position
                            for i = 1, n do
                                local ang = ((i - 1) / n) * math.pi * 2.0
                                local px = center.x + math.cos(ang) * 2.4
                                local pz = center.z + math.sin(ang) * 2.4
                                local yaw = math.deg(math.atan(center.x - px, center.z - pz))
                                spawnSingleCloneAt(UE.Vector3(px, center.y, pz), UE.Quaternion.Euler(0, yaw, 0), true)
                            end
                            logTk("clone CIRCLE count=" .. tostring(n))
                            return
                        end
                        local freezeIt = (mode == "freeze" or mode == "statue")
                        local fwd = tr.forward
                        fwd = UE.Vector3(fwd.x, 0, fwd.z)
                        if fwd.sqrMagnitude > 0.0001 then fwd = fwd.normalized else fwd = UE.Vector3(0, 0, 1) end
                        local p = tr.position + fwd * 1.4
                        spawnSingleCloneAt(UE.Vector3(p.x, tr.position.y, p.z), tr.rotation, freezeIt)
                        logTk("clone SPAWN total=" .. tostring(#st.clones))
                    end

                    -- 6. Shader / Material Appearance FX
                    local function restoreSavedShader()
                        if st.shaderSaved == nil then return end
                        for i = 1, #st.shaderSaved do
                            local e = st.shaderSaved[i]
                            if isObjAlive(e.mat) then
                                pcall(function()
                                    if e.color ~= nil and e.mat:HasProperty("_Color") then e.mat:SetColor("_Color", e.color) end
                                    if e.mainColor ~= nil and e.mat:HasProperty("_MainColor") then e.mat:SetColor("_MainColor", e.mainColor) end
                                    if e.emission ~= nil and e.mat:HasProperty("_EmissionColor") then e.mat:SetColor("_EmissionColor", e.emission) end
                                    if e.useDither ~= nil and e.mat:HasProperty("_UseDitherAlpha") then e.mat:SetFloat("_UseDitherAlpha", e.useDither) end
                                    if e.dither ~= nil and e.mat:HasProperty("_DitherAlpha") then e.mat:SetFloat("_DitherAlpha", e.dither) end
                                    if e.metallic ~= nil and e.mat:HasProperty("_Metallic") then e.mat:SetFloat("_Metallic", e.metallic) end
                                end)
                            end
                        end
                        st.shaderSaved = nil
                    end

                    function studio.setShaderPreset(preset)
                        restoreSavedShader()
                        if preset == nil or preset == "reset" or preset == "off" or preset == "normal" then
                            st.shaderPreset = nil
                            logTk("shader RESET")
                            return
                        end
                        local tr = findPlayerAvatar()
                        if not isObjAlive(tr) then return end
                        st.shaderPreset = preset
                        st.shaderSaved = {}
                        pcall(function()
                            local smrs = tr.gameObject:GetComponentsInChildren(typeof(UE.SkinnedMeshRenderer), true)
                            if smrs == nil then return end
                            for i = 0, smrs.Length - 1 do
                                local r = smrs[i]
                                if isObjAlive(r) then
                                    local mats = r.materials
                                    if mats ~= nil then
                                        for mi = 0, mats.Length - 1 do
                                            local m = mats[mi]
                                            if m ~= nil then
                                                local rec = { mat = m }
                                                if m:HasProperty("_Color") then rec.color = m:GetColor("_Color") end
                                                if m:HasProperty("_MainColor") then rec.mainColor = m:GetColor("_MainColor") end
                                                if m:HasProperty("_EmissionColor") then rec.emission = m:GetColor("_EmissionColor") end
                                                if m:HasProperty("_UseDitherAlpha") then rec.useDither = m:GetFloat("_UseDitherAlpha") end
                                                if m:HasProperty("_DitherAlpha") then rec.dither = m:GetFloat("_DitherAlpha") end
                                                if m:HasProperty("_Metallic") then rec.metallic = m:GetFloat("_Metallic") end
                                                st.shaderSaved[#st.shaderSaved + 1] = rec

                                                if preset == "hologram" then
                                                    if m:HasProperty("_Color") then m:SetColor("_Color", UE.Color(0.25, 0.90, 1.0, 0.65)) end
                                                    if m:HasProperty("_MainColor") then m:SetColor("_MainColor", UE.Color(0.25, 0.90, 1.0, 0.65)) end
                                                    if m:HasProperty("_EmissionColor") then m:SetColor("_EmissionColor", UE.Color(0.20, 0.85, 1.0, 1.0)) end
                                                    if m:HasProperty("_UseDitherAlpha") then m:SetFloat("_UseDitherAlpha", 1.0) end
                                                    if m:HasProperty("_DitherAlpha") then m:SetFloat("_DitherAlpha", 0.52) end
                                                elseif preset == "ghost" then
                                                    if m:HasProperty("_Color") then m:SetColor("_Color", UE.Color(0.75, 0.88, 1.0, 0.45)) end
                                                    if m:HasProperty("_MainColor") then m:SetColor("_MainColor", UE.Color(0.75, 0.88, 1.0, 0.45)) end
                                                    if m:HasProperty("_UseDitherAlpha") then m:SetFloat("_UseDitherAlpha", 1.0) end
                                                    if m:HasProperty("_DitherAlpha") then m:SetFloat("_DitherAlpha", 0.34) end
                                                elseif preset == "gold" then
                                                    if m:HasProperty("_Color") then m:SetColor("_Color", UE.Color(1.0, 0.82, 0.28, 1.0)) end
                                                    if m:HasProperty("_MainColor") then m:SetColor("_MainColor", UE.Color(1.0, 0.82, 0.28, 1.0)) end
                                                    if m:HasProperty("_EmissionColor") then m:SetColor("_EmissionColor", UE.Color(0.45, 0.32, 0.05, 1.0)) end
                                                    if m:HasProperty("_Metallic") then m:SetFloat("_Metallic", 1.0) end
                                                elseif preset == "metal" or preset == "silver" then
                                                    if m:HasProperty("_Color") then m:SetColor("_Color", UE.Color(0.84, 0.88, 0.95, 1.0)) end
                                                    if m:HasProperty("_MainColor") then m:SetColor("_MainColor", UE.Color(0.84, 0.88, 0.95, 1.0)) end
                                                    if m:HasProperty("_Metallic") then m:SetFloat("_Metallic", 1.0) end
                                                else -- glow / neon / pink
                                                    local gc = (preset == "pink") and UE.Color(1.0, 0.38, 0.78, 1.0) or UE.Color(0.35, 0.92, 1.0, 1.0)
                                                    if m:HasProperty("_Color") then m:SetColor("_Color", gc) end
                                                    if m:HasProperty("_MainColor") then m:SetColor("_MainColor", gc) end
                                                    if m:HasProperty("_EmissionColor") then m:SetColor("_EmissionColor", gc) end
                                                end
                                            end
                                        end
                                    end
                                end
                            end
                        end)
                        logTk("shader PRESET=" .. tostring(preset) .. " mats=" .. tostring(#st.shaderSaved))
                    end

                    -- 7. Noclip Free-Flight & Wall-Pass Exploration (F6)
                    local function ensureNoclipBanner()
                        if isObjAlive(studio.ui.ncBanner) then return studio.ui.ncBanner end
                        local cv = ensureCanvas()
                        local root = makeRect(cv, "BASSAPS_NoclipBanner", 0.5, 0, 0.5, 0, 0, 74, 680, 32, UE.Color(0.08, 0.05, 0.18, 0.84))
                        pcall(function() root:GetComponent(typeof(UI.Image)).raycastTarget = false end)
                        local _, txt = makeText(root, "NcText", "<color=#F472B6><b>NOCLIP FLY ON</b></color>  WASD:飛行 / Space,E:上昇 / Q,Ctrl:下降 / Shift:3倍速 / <b>F6:解除</b>", 14, UE.TextAnchor.MiddleCenter, UE.Color(0.96, 0.96, 1, 1))
                        txt.raycastTarget = false
                        studio.ui.ncBanner = root
                        root:SetActive(false)
                        return root
                    end

                    function studio.setNoclipSpeed(spd)
                        st.noclipSpeed = math.max(1.0, math.min(60.0, spd))
                    end

                    function studio.setNoclip(enable)
                        if enable then
                            local tr = findPlayerAvatar()
                            if not isObjAlive(tr) then return end
                            st.noclipTr = tr
                            local p = tr.position
                            st.noclipPos = UE.Vector3(p.x, p.y, p.z)
                            pcall(function()
                                local cc = tr.gameObject:GetComponent(typeof(UE.CharacterController))
                                if not isObjAlive(cc) and tr.parent ~= nil then
                                    cc = tr.parent.gameObject:GetComponent(typeof(UE.CharacterController))
                                end
                                if isObjAlive(cc) then
                                    st.noclipCc = cc
                                    cc.enabled = false
                                end
                            end)
                            st.noclip = true
                            local b = ensureNoclipBanner()
                            b:SetActive(rawget(_G, "__BASSAPS_UI_HIDDEN") ~= true)
                            logTk("noclip ON")
                        else
                            st.noclip = false
                            if isObjAlive(st.noclipCc) then pcall(function() st.noclipCc.enabled = true end) end
                            st.noclipCc = nil
                            st.noclipTr = nil
                            st.noclipPos = nil
                            if isObjAlive(studio.ui.ncBanner) then studio.ui.ncBanner:SetActive(false) end
                            logTk("noclip OFF")
                        end
                    end

                    local function tickNoclip(dt)
                        if not st.noclip then return end
                        local tr = findPlayerAvatar()
                        if not isObjAlive(tr) then return end
                        st.noclipTr = tr
                        if isObjAlive(studio.ui.ncBanner) then
                            local hideUi = rawget(_G, "__BASSAPS_UI_HIDDEN") == true
                            if studio.ui.ncBanner.activeSelf ~= (not hideUi) then
                                studio.ui.ncBanner:SetActive(not hideUi)
                            end
                        end
                        if isObjAlive(st.noclipCc) and st.noclipCc.enabled then
                            pcall(function() st.noclipCc.enabled = false end)
                        end
                        if tk.state.freecam or isTypingInInputField() then return end
                        pcall(function()
                            local mc = getMainCamera()
                            if not isObjAlive(mc) then return end
                            local mult = 1.0
                            if keyHeld(UE.KeyCode.LeftShift, "left shift") then mult = 3.0
                            elseif keyHeld(UE.KeyCode.LeftAlt, "left alt") then mult = 0.25 end
                            local spd = (st.noclipSpeed or 12.0) * mult * dt
                            local fwd = mc.transform.forward
                            local right = mc.transform.right
                            local move = UE.Vector3(0, 0, 0)
                            if keyHeld(UE.KeyCode.W, "w") then move = move + fwd end
                            if keyHeld(UE.KeyCode.S, "s") then move = move - fwd end
                            if keyHeld(UE.KeyCode.D, "d") then move = move + right end
                            if keyHeld(UE.KeyCode.A, "a") then move = move - right end
                            if keyHeld(UE.KeyCode.Space, "space") or keyHeld(UE.KeyCode.E, "e") then move = move + UE.Vector3(0, 1, 0) end
                            if keyHeld(UE.KeyCode.Q, "q") or keyHeld(UE.KeyCode.LeftControl, "left ctrl") then move = move - UE.Vector3(0, 1, 0) end
                            if st.noclipPos == nil then st.noclipPos = tr.position end
                            st.noclipPos = st.noclipPos + move * spd
                            tr.position = st.noclipPos
                        end)
                    end

                    function studio.resetAll()
                        studio.setMood("reset")
                        studio.setSpotlight("off", "white", nil)
                        studio.setWeather("clear")
                        studio.clearGallery(nil)
                        studio.handlePose("reset", nil)
                        studio.handleClone("clear", 1)
                        studio.setShaderPreset("reset")
                        studio.setNoclip(false)
                    end

                    _G.__BASSAPS_STUDIO_BEFORE_RENDER = function()
                        if st.noclip and isObjAlive(st.noclipTr) and st.noclipPos ~= nil then
                            pcall(function() st.noclipTr.position = st.noclipPos end)
                        end
                    end

                    _G.__BASSAPS_STUDIO_TICK = function(fc, dt)
                        if keyDown(UE.KeyCode.F6, "f6") then
                            studio.setNoclip(not st.noclip)
                        end
                        if st.poseFrozen and isObjAlive(st.poseAnim) then
                            pcall(function() if st.poseAnim.speed ~= 0.0 then st.poseAnim.speed = 0.0 end end)
                        end
                        tickNoclip(dt)
                        if studio._tickWorld ~= nil then pcall(studio._tickWorld, dt) end
                    end

                    logTk("studio Char PartB ready")
                end)
                """;
    }
}
