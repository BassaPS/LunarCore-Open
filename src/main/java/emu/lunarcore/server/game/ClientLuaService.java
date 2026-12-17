package emu.lunarcore.server.game;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import emu.lunarcore.Config;
import emu.lunarcore.Config.WatermarkConfig;
import emu.lunarcore.LunarCore;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.packet.SessionState;
import emu.lunarcore.server.packet.send.PacketClientDownloadDataScNotify;

/**
 * Sends a server-configured client watermark ("VersionText") via ClientDownloadDataScNotify.
 * Configured solely through serverOptions.watermark in config.json (no client /wm override command).
 */
public final class ClientLuaService {
    public static final String CLIENT_VERSION_LABEL = "OSBETAWin4.7.54";
    private static final Set<GameSession> SCENE_READY_SENT =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final ScheduledExecutorService LOGIN_DISPATCH_EXECUTOR =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "ClientLua-LoginDispatch");
                t.setDaemon(true);
                return t;
            });

    private ClientLuaService() {
    }

    public static void sendLoginScriptsOnSceneReady(GameSession session, String trigger) {
        if (session == null || session.getPlayer() == null) {
            return;
        }
        Config config = LunarCore.getConfig();
        WatermarkConfig wm = (config != null && config.getServerOptions() != null)
                ? config.getServerOptions().getWatermark()
                : new WatermarkConfig();
        if (wm == null || !wm.enabled) {
            return;
        }
        if (SCENE_READY_SENT.add(session)) {
            LOGIN_DISPATCH_EXECUTOR.schedule(() -> {
                try {
                    if (session.getState() == SessionState.ACTIVE && session.getPlayer() != null) {
                        sendWatermark(session);
                    }
                } catch (Exception e) {
                    LunarCore.getLogger().warn("Failed to dispatch watermark script: {}", e.getMessage());
                }
            }, 1200L, TimeUnit.MILLISECONDS);
        }
    }

    public static void sendWatermark(GameSession session) {
        if (session == null || session.getPlayer() == null) {
            return;
        }
        Config config = LunarCore.getConfig();
        WatermarkConfig wm = (config != null && config.getServerOptions() != null)
                ? config.getServerOptions().getWatermark()
                : new WatermarkConfig();
        if (wm == null || !wm.enabled) {
            return;
        }
        String lua = buildWatermarkCoreLua(session.getPlayer(), wm) + "\n" + buildWatermarkMaintainerLua();
        session.send(new PacketClientDownloadDataScNotify(lua));
    }

    private static String buildWatermarkCoreLua(Player player, WatermarkConfig wm) {
        WatermarkConfig cfg = wm != null ? wm : new WatermarkConfig();
        int fontSize = clampFontSize(cfg.fontSize);

        String l1 = applyPlaceholders(cfg.line1Template == null ? "" : cfg.line1Template, player);
        String l2 = applyPlaceholders(cfg.line2Template == null ? "" : cfg.line2Template, player);
        String plainText;
        if (!l1.isEmpty() && !l2.isEmpty()) {
            plainText = l1 + "\n" + l2;
        } else {
            plainText = !l1.isEmpty() ? l1 : l2;
        }

        String formatted = cfg.useGradient
                ? applyGradientRichText(plainText, cfg.gradientStartColor, cfg.gradientEndColor)
                : plainText;

        String escaped = escapeLuaString(formatted);
        return "local function __lc_apply_wm()\n"
                + "    local vGo = CS.UnityEngine.GameObject.Find(\"VersionText\")\n"
                + "    if vGo == nil then return false end\n"
                + "    local vt = vGo:GetComponent(\"Text\")\n"
                + "    if vt == nil then return false end\n"
                + "    vt.supportRichText = true\n"
                + "    vt.fontSize = " + fontSize + "\n"
                + "    vt.text = \"" + escaped + "\"\n"
                + "    _G.__LC_WM_TARGET = { text = vt.text, fontSize = vt.fontSize }\n"
                + "    return true\n"
                + "end\n"
                + "pcall(__lc_apply_wm)\n";
    }

    private static String buildWatermarkMaintainerLua() {
        return "pcall(function()\n"
                + "    local UE = CS.UnityEngine\n"
                + "    _G.__LC_WM_TICK = function()\n"
                + "        local fc = 0\n"
                + "        local okFc, valFc = pcall(function() return UE.Time.frameCount end)\n"
                + "        if okFc and valFc ~= nil then\n"
                + "            fc = valFc\n"
                + "            if rawget(_G, \"__LC_WM_LAST_FRAME\") == fc then return end\n"
                + "            _G.__LC_WM_LAST_FRAME = fc\n"
                + "        end\n"
                + "        if (fc % 30) == 0 then\n"
                + "            local target = rawget(_G, \"__LC_WM_TARGET\")\n"
                + "            if target ~= nil then\n"
                + "                pcall(function()\n"
                + "                    local vGo = UE.GameObject.Find(\"VersionText\")\n"
                + "                    if vGo == nil then return end\n"
                + "                    local vt = vGo:GetComponent(\"Text\")\n"
                + "                    if vt == nil then return end\n"
                + "                    if vt.text ~= target.text or vt.fontSize ~= target.fontSize then\n"
                + "                        vt.supportRichText = true\n"
                + "                        vt.text = target.text\n"
                + "                        vt.fontSize = target.fontSize\n"
                + "                    end\n"
                + "                end)\n"
                + "            end\n"
                + "        end\n"
                + "    end\n"
                + "    if not rawget(_G, \"__LC_WM_HOOKED\") then\n"
                + "        local trampoline = function()\n"
                + "            local t = rawget(_G, \"__LC_WM_TICK\")\n"
                + "            if t ~= nil then pcall(t) end\n"
                + "        end\n"
                + "        local ok1 = pcall(function() UE.Application.onBeforeRender('+', trampoline) end)\n"
                + "        if not ok1 then\n"
                + "            ok1 = pcall(function() UE.Application.add_onBeforeRender(trampoline) end)\n"
                + "        end\n"
                + "        if ok1 then _G.__LC_WM_HOOKED = true end\n"
                + "    end\n"
                + "end)\n";
    }

    public static String applyPlaceholders(String template, Player player) {
        String nickname = (player != null && player.getName() != null && !player.getName().isBlank())
                ? player.getName() : "Trailblazer";
        String uid = player != null ? Integer.toString(player.getUid()) : "0";
        String serverName = (LunarCore.getConfig() != null && LunarCore.getConfig().getGameServer() != null
                && LunarCore.getConfig().getGameServer().getName() != null)
                ? LunarCore.getConfig().getGameServer().getName() : "LunarCore";
        String serverId = (LunarCore.getConfig() != null && LunarCore.getConfig().getGameServer() != null
                && LunarCore.getConfig().getGameServer().getId() != null)
                ? LunarCore.getConfig().getGameServer().getId() : "lunar_core";

        return template
                .replace("{nickname}", nickname)
                .replace("{uid}", uid)
                .replace("{serverName}", serverName)
                .replace("{serverId}", serverId)
                .replace("{version}", CLIENT_VERSION_LABEL);
    }

    public static String applyGradientRichText(String text, String startHex, String endHex) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        int[] start = parseHexRgb(startHex, new int[]{0x54, 0xC3, 0xF7});
        int[] end = parseHexRgb(endHex, new int[]{0xC6, 0x73, 0xAA});

        String[] lines = text.split("\n", -1);
        StringBuilder out = new StringBuilder();
        for (int li = 0; li < lines.length; li++) {
            if (li > 0) {
                out.append('\n');
            }
            String line = lines[li];
            int[] codePoints = line.codePoints().toArray();
            int len = codePoints.length;
            for (int i = 0; i < len; i++) {
                int cp = codePoints[i];
                if (Character.isWhitespace(cp)) {
                    out.appendCodePoint(cp);
                    continue;
                }
                double t = len <= 1 ? 0.0 : (double) i / (double) (len - 1);
                int r = (int) Math.round(start[0] + (end[0] - start[0]) * t);
                int g = (int) Math.round(start[1] + (end[1] - start[1]) * t);
                int b = (int) Math.round(start[2] + (end[2] - start[2]) * t);
                out.append(String.format("<color=#%02X%02X%02X>", r, g, b));
                out.appendCodePoint(cp);
                out.append("</color>");
            }
        }
        return out.toString();
    }

    private static int[] parseHexRgb(String hex, int[] fallback) {
        if (hex == null) {
            return fallback;
        }
        String clean = hex.trim();
        if (clean.startsWith("#")) {
            clean = clean.substring(1);
        }
        if (clean.length() != 6) {
            return fallback;
        }
        try {
            return new int[]{
                    Integer.parseInt(clean.substring(0, 2), 16),
                    Integer.parseInt(clean.substring(2, 4), 16),
                    Integer.parseInt(clean.substring(4, 6), 16)
            };
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static int clampFontSize(int size) {
        return Math.max(12, Math.min(200, size));
    }

    public static String escapeLuaString(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\n' -> sb.append("\\n");
                case '\r' -> {
                }
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}
