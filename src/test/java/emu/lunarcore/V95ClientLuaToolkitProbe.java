package emu.lunarcore;

import java.util.List;
import java.util.Set;

import emu.lunarcore.command.CommandManager;
import emu.lunarcore.command.commands.AnnounceCommand;
import emu.lunarcore.command.commands.CinemaCommand;
import emu.lunarcore.command.commands.CloneCommand;
import emu.lunarcore.command.commands.DitherCommand;
import emu.lunarcore.command.commands.FovCommand;
import emu.lunarcore.command.commands.FpsCommand;
import emu.lunarcore.command.commands.FreecamCommand;
import emu.lunarcore.command.commands.GalleryCommand;
import emu.lunarcore.command.commands.HideUiCommand;
import emu.lunarcore.command.commands.MoodCommand;
import emu.lunarcore.command.commands.MoveSpeedCommand;
import emu.lunarcore.command.commands.NoclipCommand;
import emu.lunarcore.command.commands.PanelCommand;
import emu.lunarcore.command.commands.PerfHudCommand;
import emu.lunarcore.command.commands.PoseCommand;
import emu.lunarcore.command.commands.ScaleCommand;
import emu.lunarcore.command.commands.ShaderCommand;
import emu.lunarcore.command.commands.SignCommand;
import emu.lunarcore.command.commands.SpeedCommand;
import emu.lunarcore.command.commands.StatusCommand;
import emu.lunarcore.command.commands.WeatherCommand;
import emu.lunarcore.server.game.ClientLuaService;
import emu.lunarcore.server.game.ClientLuaStudio;
import emu.lunarcore.server.game.ClientLuaToolkit;

public final class V95ClientLuaToolkitProbe {
    private static int checks = 0;

    private static void expect(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError("FAILED: " + label);
        }
        checks++;
    }

    /**
     * Lightweight Lua lexical + block-balance checker.
     * Verifies quotes, comments, (), {}, [], and function/if-then/for-do/while-do vs end counts.
     */
    private static void assertValidLuaStructure(String lua, String label) {
        expect(lua != null && !lua.isBlank(), label + ": non-empty");
        int parens = 0;
        int braces = 0;
        int brackets = 0;
        int blockDepth = 0;
        int n = lua.length();
        int i = 0;
        while (i < n) {
            char c = lua.charAt(i);
            // Line comment --
            if (c == '-' && i + 1 < n && lua.charAt(i + 1) == '-') {
                i += 2;
                while (i < n && lua.charAt(i) != '\n') i++;
                continue;
            }
            // String literal "..." or '...'
            if (c == '"' || c == '\'') {
                char q = c;
                i++;
                boolean closed = false;
                while (i < n) {
                    char ch = lua.charAt(i);
                    if (ch == '\\') {
                        i += 2;
                        continue;
                    }
                    if (ch == '\n') {
                        throw new AssertionError("Unescaped newline inside Lua string in " + label);
                    }
                    if (ch == q) {
                        closed = true;
                        i++;
                        break;
                    }
                    i++;
                }
                expect(closed, label + ": closed string literal");
                continue;
            }
            if (c == '(') parens++;
            else if (c == ')') { parens--; if (parens < 0) throw new AssertionError("Unmatched ')' in " + label); }
            else if (c == '{') braces++;
            else if (c == '}') { braces--; if (braces < 0) throw new AssertionError("Unmatched '}' in " + label); }
            else if (c == '[') brackets++;
            else if (c == ']') { brackets--; if (brackets < 0) throw new AssertionError("Unmatched ']' in " + label); }
            else if (Character.isLetter(c) || c == '_') {
                int start = i;
                while (i < n && (Character.isLetterOrDigit(lua.charAt(i)) || lua.charAt(i) == '_')) i++;
                String word = lua.substring(start, i);
                // Check previous non-whitespace char isn't '.' or ':' (field/method names like .end or :do)
                int prev = start - 1;
                while (prev >= 0 && lua.charAt(prev) == ' ') prev--;
                boolean isMember = prev >= 0 && (lua.charAt(prev) == '.' || lua.charAt(prev) == ':');
                if (!isMember) {
                    switch (word) {
                        case "function", "if", "for", "while" -> blockDepth++;
                        case "end" -> {
                            blockDepth--;
                            if (blockDepth < 0) {
                                throw new AssertionError("Extra 'end' in " + label + " near offset " + start);
                            }
                        }
                        default -> { }
                    }
                }
                continue;
            }
            i++;
        }
        expect(parens == 0, label + ": balanced () (got " + parens + ")");
        expect(braces == 0, label + ": balanced {} (got " + braces + ")");
        expect(brackets == 0, label + ": balanced [] (got " + brackets + ")");
        expect(blockDepth == 0, label + ": balanced function/if/for/while..end (got " + blockDepth + ")");
    }

    public static void main(String[] args) {
        // 1. Clamp boundary checks
        expect(ClientLuaToolkit.clampFps(0) == -1, "fps 0 -> unlimited -1");
        expect(ClientLuaToolkit.clampFps(-5) == -1, "fps negative -> unlimited -1");
        expect(ClientLuaToolkit.clampFps(10) == ClientLuaToolkit.MIN_FPS, "fps min clamp");
        expect(ClientLuaToolkit.clampFps(144) == 144, "fps 144 preserved");
        expect(ClientLuaToolkit.clampFps(9999) == ClientLuaToolkit.MAX_FPS, "fps max clamp");

        expect(ClientLuaToolkit.clampSpeed(-1.0) == 0.0, "speed min clamp 0");
        expect(ClientLuaToolkit.clampSpeed(0.25) == 0.25, "speed slowmo 0.25");
        expect(ClientLuaToolkit.clampSpeed(99.0) == ClientLuaToolkit.MAX_SPEED, "speed max clamp");
        expect(ClientLuaToolkit.clampSpeed(Double.NaN) == 1.0, "speed NaN fallback");

        expect(ClientLuaToolkit.clampFov(5.0) == ClientLuaToolkit.MIN_FOV, "fov min clamp");
        expect(ClientLuaToolkit.clampFov(75.0) == 75.0, "fov 75 preserved");
        expect(ClientLuaToolkit.clampFov(200.0) == ClientLuaToolkit.MAX_FOV, "fov max clamp");

        expect(ClientLuaToolkit.clampScale(0.01) == ClientLuaToolkit.MIN_SCALE, "scale min clamp");
        expect(ClientLuaToolkit.clampScale(2.5) == 2.5, "scale 2.5 preserved");
        expect(ClientLuaToolkit.clampScale(50.0) == ClientLuaToolkit.MAX_SCALE, "scale max clamp");

        expect(ClientLuaToolkit.clampMoveSpeed(0.5) == 1.0, "moveSpeed min clamp");
        expect(ClientLuaToolkit.clampMoveSpeed(2.0) == 2.0, "moveSpeed 2.0 preserved");
        expect(ClientLuaToolkit.clampMoveSpeed(10.0) == ClientLuaToolkit.MAX_MOVE_SPEED, "moveSpeed max clamp");

        expect(ClientLuaToolkit.clampFreecamSpeed(0.1) == 1.0, "freecamSpeed min clamp");
        expect(ClientLuaToolkit.clampFreecamSpeed(500.0) == ClientLuaToolkit.MAX_FREECAM_SPEED, "freecamSpeed max clamp");

        expect(ClientLuaToolkit.clampAnnounceSeconds(0) == 1, "announce min seconds");
        expect(ClientLuaToolkit.clampAnnounceSeconds(120) == 60, "announce max seconds");

        // 2. Lua core & UI modules + hook integration checks
        String coreLua = ClientLuaToolkit.buildToolkitCoreLua();
        String uiLua = ClientLuaToolkit.buildToolkitUiLua();
        String compactCoreLua = ClientLuaToolkit.compactLua(coreLua);
        String compactUiLua = ClientLuaToolkit.compactLua(uiLua);
        String hookLua = ClientLuaService.buildFrameHookInstallerLua();
        assertValidLuaStructure(coreLua, "toolkitCoreLua");
        assertValidLuaStructure(uiLua, "toolkitUiLua");
        assertValidLuaStructure(compactCoreLua, "compactToolkitCoreLua");
        assertValidLuaStructure(compactUiLua, "compactToolkitUiLua");
        assertValidLuaStructure(hookLua, "frameHookInstallerLua");
        assertValidLuaStructure(ClientLuaService.buildHideUiHotkeyInstallerLua(), "hideUiHotkeyInstallerLua");
        int compactCoreBytes = compactCoreLua.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        int compactUiBytes = compactUiLua.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        expect(compactCoreBytes < ClientLuaToolkit.MAX_SAFE_SINGLE_PACKET_BYTES,
                "compact toolkit core fits safely inside single KCP packet (" + compactCoreBytes + " bytes < 32768)");
        expect(compactUiBytes < ClientLuaToolkit.MAX_SAFE_SINGLE_PACKET_BYTES,
                "compact toolkit UI fits safely inside single KCP packet (" + compactUiBytes + " bytes < 32768)");
        String combinedLua = coreLua + "\n" + uiLua;

        expect(hookLua.contains("__BASSAPS_TOOLKIT_TICK"), "frame hook invokes toolkit tick");
        expect(combinedLua.contains("__BASSAPS_TK_CANVAS"), "core defines overlay canvas");
        expect(combinedLua.contains("targetFrameRate"), "core handles FPS unlock");
        expect(combinedLua.contains("s_SimulationController"), "core handles native HSR SimulationController speed");
        expect(combinedLua.contains("BattleInstanceRef"), "core handles native BattleInstance GameWorld TimeScaleStack");
        expect(ClientLuaService.buildHideUiHotkeyInstallerLua().contains("s_BillboardRoot"), "HideUI hides s_BillboardRoot damage/buff/HP bars");
        expect(ClientLuaService.buildHideUiHotkeyInstallerLua().contains("UIRoot/BelowPage"), "HideUI hides BelowPage damage/buff numbers");
        expect(combinedLua.contains("PauseCameraUpdate"), "core pauses native PipelineCameraEngine for freecam");
        expect(combinedLua.contains("__BASSAPS_BEFORE_RENDER"), "core installs post-LateUpdate onBeforeRender camera override");
        expect(combinedLua.contains("GetLocalPlayer"), "core uses AdventureStatic.GetLocalPlayer for scale/movespeed");
        expect(combinedLua.contains("_UseDitherAlpha"), "core handles close-up dither disable");
        expect(combinedLua.contains("BASSAPS_PerfHud"), "UI handles realtime perf HUD");
        expect(combinedLua.contains("BASSAPS_QuickPanel"), "UI handles F9 quick panel");
        expect(combinedLua.contains("BASSAPS_Announce"), "UI handles server announcement telop");
        expect(combinedLua.contains("BASSAPS_Cinema"), "UI handles cinematic 21:9 letterbox");
        expect(combinedLua.contains("KeyCode.F7") && combinedLua.contains("KeyCode.F8") && combinedLua.contains("KeyCode.F9"),
                "UI registers F7/F8/F9 hotkeys");

        // 3. Action builders & escaping checks
        List<String> actions = List.of(
                ClientLuaToolkit.buildFpsActionLua(120),
                ClientLuaToolkit.buildFpsActionLua(null),
                ClientLuaToolkit.buildSpeedActionLua(0.0),
                ClientLuaToolkit.buildSpeedActionLua(3.0),
                ClientLuaToolkit.buildSpeedActionLua(null),
                ClientLuaToolkit.buildFreecamActionLua("on", 15.0),
                ClientLuaToolkit.buildFreecamActionLua("off", null),
                ClientLuaToolkit.buildFovActionLua(45.0),
                ClientLuaToolkit.buildFovActionLua(null),
                ClientLuaToolkit.buildDitherActionLua("off"),
                ClientLuaToolkit.buildDitherActionLua("on"),
                ClientLuaToolkit.buildPerfHudActionLua("on"),
                ClientLuaToolkit.buildPanelActionLua("toggle"),
                ClientLuaToolkit.buildPanelActionLua("reset"),
                ClientLuaToolkit.buildScaleActionLua(0.5),
                ClientLuaToolkit.buildScaleActionLua(null),
                ClientLuaToolkit.buildMoveSpeedActionLua(2.2),
                ClientLuaToolkit.buildMoveSpeedActionLua(null),
                ClientLuaToolkit.buildCinemaActionLua("wide", 0.155),
                ClientLuaToolkit.buildCinemaActionLua("off", null),
                ClientLuaToolkit.buildAnnounceActionLua("BASSAPS \"重要\" お知らせ", "テスト\\改行\nあり\"OK\"", 12),
                ClientLuaToolkit.buildAnnounceClearActionLua(),
                ClientLuaToolkit.buildResetAllActionLua()
        );
        for (int idx = 0; idx < actions.size(); idx++) {
            assertValidLuaStructure(actions.get(idx), "action[" + idx + "]");
        }
        String annLua = ClientLuaToolkit.buildAnnounceActionLua("テスト", "a\"b\\c\nd", 10);
        expect(annLua.contains("a\\\"b\\\\c\\nd"), "announcement properly escapes quotes/backslashes/newlines");

        // 4. Command registration & non-collision verification
        CommandManager cm = new CommandManager();
        expect(cm.getCommands().get("fps") instanceof FpsCommand, "/fps registered");
        expect(cm.getCommands().get("speed") instanceof SpeedCommand, "/speed registered");
        expect(cm.getCommands().get("pause") instanceof SpeedCommand, "/pause alias registered");
        expect(cm.getCommands().get("freecam") instanceof FreecamCommand, "/freecam registered");
        expect(cm.getCommands().get("fov") instanceof FovCommand, "/fov registered");
        expect(cm.getCommands().get("dither") instanceof DitherCommand, "/dither registered");
        expect(cm.getCommands().get("perf") instanceof PerfHudCommand, "/perf registered");
        expect(cm.getCommands().get("panel") instanceof PanelCommand, "/panel registered");
        expect(cm.getCommands().get("scale") instanceof ScaleCommand, "/scale registered");
        expect(cm.getCommands().get("movespeed") instanceof MoveSpeedCommand, "/movespeed registered");
        expect(cm.getCommands().get("cinema") instanceof CinemaCommand, "/cinema registered");
        expect(cm.getCommands().get("sign") instanceof SignCommand, "/sign registered");
        expect(cm.getCommands().get("announce") instanceof AnnounceCommand, "/announce registered");
        // Verify existing commands were NOT clobbered
        expect(cm.getCommands().get("hideui") instanceof HideUiCommand, "/hideui preserved");
        expect(cm.getCommands().get("hud") instanceof HideUiCommand, "/hud alias preserved");
        expect(cm.getCommands().get("stats") instanceof StatusCommand, "/stats alias preserved");

        // 5. Announce authorization checks
        expect(AnnounceCommand.isAuthorizedSender(null), "console sender authorized for /announce");
        Set<String> expectedLabels = Set.of("fps", "speed", "freecam", "fov", "dither", "perf", "panel", "scale", "movespeed", "cinema", "announce");
        for (String lbl : expectedLabels) {
            expect(cm.getLabels().containsKey(lbl), "label registered: " + lbl);
        }

        // 6. Guide board image loading & chunking checks
        String b64 = ClientLuaToolkit.getGuideBoardBase64(true);
        expect(b64 != null && b64.length() > 10_000, "bundled guide board jpg loads cleanly (" + (b64 == null ? 0 : b64.length()) + " chars)");
        List<String> chunkLuas = ClientLuaToolkit.buildGuideBoardChunkLuas(b64);
        expect(chunkLuas.size() >= 4, "guide board splits into safe KCP chunks");
        for (int ci = 0; ci < chunkLuas.size(); ci++) {
            assertValidLuaStructure(chunkLuas.get(ci), "guideChunk[" + ci + "]");
        }
        assertValidLuaStructure(ClientLuaToolkit.buildGuideBoardSpawnActionLua(0.1, 2.3, -1.4, 1.0), "guideSpawnAction");
        assertValidLuaStructure(ClientLuaToolkit.buildGuideBoardHereActionLua(1.0), "guideHereAction");
        assertValidLuaStructure(ClientLuaToolkit.buildGuideBoardScreenActionLua("toggle"), "guideScreenAction");
        assertValidLuaStructure(ClientLuaToolkit.buildGuideBoardHideActionLua(), "guideHideAction");
        expect(ClientLuaToolkit.isInitialSpawnScene(GameConstants.START_PLANE_ID, GameConstants.START_FLOOR_ID), "initial spawn scene matcher works");
        expect(!ClientLuaToolkit.isInitialSpawnScene(10000, 10000000), "non-spawn scene rejected");
        long t1 = emu.lunarcore.server.packet.send.PacketClientDownloadDataScNotify.nextEpochSeconds();
        long t2 = emu.lunarcore.server.packet.send.PacketClientDownloadDataScNotify.nextEpochSeconds();
        int v1 = emu.lunarcore.server.packet.send.PacketClientDownloadDataScNotify.nextVersion();
        int v2 = emu.lunarcore.server.packet.send.PacketClientDownloadDataScNotify.nextVersion();
        expect(t2 > t1 && v2 > v1, "ClientDownloadDataScNotify version and epochSeconds strictly increase across rapid sends");

        // 7. Studio Part A & Part B Lua size, local count, syntax, poster assets, and 7 commands
        String studioWorld = ClientLuaStudio.buildStudioWorldLua();
        String studioChar = ClientLuaStudio.buildStudioCharLua();
        String compactStudioWorld = ClientLuaToolkit.compactLua(studioWorld);
        String compactStudioChar = ClientLuaToolkit.compactLua(studioChar);
        assertValidLuaStructure(studioWorld, "studioWorldLua");
        assertValidLuaStructure(studioChar, "studioCharLua");
        assertValidLuaStructure(compactStudioWorld, "compactStudioWorldLua");
        assertValidLuaStructure(compactStudioChar, "compactStudioCharLua");
        int swBytes = compactStudioWorld.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        int scBytes = compactStudioChar.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        expect(swBytes < ClientLuaToolkit.MAX_SAFE_SINGLE_PACKET_BYTES,
                "compact studio world fits inside KCP packet (" + swBytes + " bytes < 32768)");
        expect(scBytes < ClientLuaToolkit.MAX_SAFE_SINGLE_PACKET_BYTES,
                "compact studio char fits inside KCP packet (" + scBytes + " bytes < 32768)");
        int swLocals = compactStudioWorld.split("\\blocal\\b", -1).length - 1;
        int scLocals = compactStudioChar.split("\\blocal\\b", -1).length - 1;
        expect(swLocals < 180 && scLocals < 180,
                "studio local keyword counts safely below Lua 200 cap (world=" + swLocals + ", char=" + scLocals + ")");

        List<String> studioActions = List.of(
                ClientLuaStudio.buildMoodActionLua("sunset"),
                ClientLuaStudio.buildMoodActionLua("reset"),
                ClientLuaStudio.buildSpotlightActionLua("on", "warm", 4.0),
                ClientLuaStudio.buildWeatherActionLua("sakura"),
                ClientLuaStudio.buildWeatherActionLua("aura"),
                ClientLuaStudio.buildWeatherActionLua("trail"),
                ClientLuaStudio.buildGalleryArchActionLua(0.95),
                ClientLuaStudio.buildGalleryHereActionLua("studio", 1.0),
                ClientLuaStudio.buildGalleryClearActionLua(null),
                ClientLuaStudio.buildPoseActionLua("freeze", null),
                ClientLuaStudio.buildPoseActionLua("play", "1"),
                ClientLuaStudio.buildCloneActionLua("circle", 4),
                ClientLuaStudio.buildShaderActionLua("hologram"),
                ClientLuaStudio.buildNoclipActionLua("on", 15.0)
        );
        for (int si = 0; si < studioActions.size(); si++) {
            assertValidLuaStructure(studioActions.get(si), "studioAction[" + si + "]");
        }
        for (String key : List.of("guide", "studio", "info")) {
            String pb64 = ClientLuaStudio.loadPosterBase64(key);
            expect(pb64 != null && pb64.length() > 10_000, "bundled poster loads: " + key);
            List<String> pChunks = ClientLuaStudio.buildPosterChunkLuas(key, pb64);
            expect(pChunks.size() >= 4, "poster chunks generated: " + key);
            assertValidLuaStructure(pChunks.get(0), "posterBegin[" + key + "]");
            assertValidLuaStructure(pChunks.get(pChunks.size() - 1), "posterCommit[" + key + "]");
        }
        expect(cm.getCommands().get("mood") instanceof MoodCommand, "/mood registered");
        expect(cm.getCommands().get("light") instanceof MoodCommand, "/light alias registered");
        expect(cm.getCommands().get("weather") instanceof WeatherCommand, "/weather registered");
        expect(cm.getCommands().get("gallery") instanceof GalleryCommand, "/gallery registered");
        expect(cm.getCommands().get("pose") instanceof PoseCommand, "/pose registered");
        expect(cm.getCommands().get("clone") instanceof CloneCommand, "/clone registered");
        expect(cm.getCommands().get("shader") instanceof ShaderCommand, "/shader registered");
        expect(cm.getCommands().get("noclip") instanceof NoclipCommand, "/noclip registered");
        expect(cm.getCommands().get("fly") instanceof NoclipCommand, "/fly alias registered");

        System.out.println("V95_CLIENT_LUA_TOOLKIT_PROBE_PASS checks=" + checks);
    }
}
