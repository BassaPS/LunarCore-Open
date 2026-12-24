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
 * Generates and sends server-side XLua scripts via ClientDownloadDataScNotify (CmdId 97)
 * for the bottom-left BassaPS gradient watermark ("VersionText") and safe UI Hide/Show
 * toggle (/hideui + F10 hotkey).
 */
public final class ClientLuaService {
    public static final String CLIENT_VERSION_LABEL = "OSBETAWin4.8.51";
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

    /**
     * Schedules the initial watermark + F10 HideUI scripts once the client finishes loading
     * into the active world (SetClientPausedCsReq(false) / GetSceneMapInfoCsReq / EnterSectionCsReq).
     * A 1.2s delay ensures the client is fully past the loading screen and idle in gameplay.
     */
    public static void sendLoginScriptsOnSceneReady(GameSession session, String trigger) {
        if (session == null || session.getPlayer() == null) {
            return;
        }
        if (SCENE_READY_SENT.add(session)) {
            LOGIN_DISPATCH_EXECUTOR.schedule(() -> {
                try {
                    if (session.getState() == SessionState.ACTIVE && session.getPlayer() != null) {
                        sendLoginScripts(session);
                        LunarCore.getLogger().info(
                                "[UID: {}] Sent login ClientLua (watermark + F10 HideUI) after {}",
                                session.getPlayer().getUid(), trigger);
                    }
                } catch (Exception e) {
                    LunarCore.getLogger().warn("Failed to dispatch login ClientLua: {}", e.getMessage());
                }
            }, 1200L, TimeUnit.MILLISECONDS);
        }
    }

    public static void sendLoginScripts(GameSession session) {
        if (session == null || session.getPlayer() == null) {
            return;
        }
        Config config = LunarCore.getConfig();
        WatermarkConfig wm = (config != null && config.getServerOptions() != null)
                ? config.getServerOptions().getWatermark()
                : new WatermarkConfig();

        StringBuilder lua = new StringBuilder();
        if (wm != null && wm.enabled) {
            lua.append(buildWatermarkCoreLua(session.getPlayer(), wm, null, null));
            lua.append("\n");
        }
        lua.append(buildHideUiCoreLua());
        lua.append("\n");
        lua.append(buildFrameHookInstallerLua());
        session.send(new PacketClientDownloadDataScNotify(ClientLuaToolkit.compactLua(lua.toString())));
        session.send(new PacketClientDownloadDataScNotify(ClientLuaToolkit.compactLua(ClientLuaToolkit.buildToolkitCoreLua())));
        session.send(new PacketClientDownloadDataScNotify(ClientLuaToolkit.compactLua(ClientLuaToolkit.buildToolkitUiLua())));
        ClientLuaStudio.sendStudioModules(session);
        ClientLuaCombat.sendCombatModule(session);
        Player player = session.getPlayer();
        if (player != null) {
            ClientLuaCombat.sendTabletSync(session, player, false);
        }
        if (player != null && ClientLuaToolkit.isInitialSpawnScene(player.getPlaneId(), player.getFloorId())) {
            ClientLuaToolkit.syncGuideBoardForScene(session, player.getPlaneId(), player.getFloorId());
        }
    }

    public static void sendWatermark(GameSession session, String customText, Integer customFontSize) {
        if (session == null || session.getPlayer() == null) {
            return;
        }
        Config config = LunarCore.getConfig();
        WatermarkConfig wm = (config != null && config.getServerOptions() != null)
                ? config.getServerOptions().getWatermark()
                : new WatermarkConfig();
        String lua = buildWatermarkLua(session.getPlayer(), wm, customText, customFontSize);
        session.send(new PacketClientDownloadDataScNotify(lua));
    }

    public static void sendWatermarkReset(GameSession session) {
        if (session == null) {
            return;
        }
        String lua = """
                pcall(function()
                    local vGo = CS.UnityEngine.GameObject.Find("VersionText")
                    if vGo == nil then return end
                    local vt = vGo:GetComponent("Text")
                    if vt == nil then return end
                    local orig = rawget(_G, "__BASSAPS_WM_ORIG")
                    if orig ~= nil then
                        vt.text = orig.text
                        vt.fontSize = orig.fontSize
                    end
                    _G.__BASSAPS_WM_TARGET = nil
                end)
                """;
        session.send(new PacketClientDownloadDataScNotify(lua));
    }

    public static void sendWatermarkHide(GameSession session) {
        if (session == null) {
            return;
        }
        String lua = """
                pcall(function()
                    local vGo = CS.UnityEngine.GameObject.Find("VersionText")
                    if vGo == nil then return end
                    local vt = vGo:GetComponent("Text")
                    if vt == nil then return end
                    if rawget(_G, "__BASSAPS_WM_ORIG") == nil then
                        _G.__BASSAPS_WM_ORIG = { text = vt.text, fontSize = vt.fontSize }
                    end
                    _G.__BASSAPS_WM_TARGET = { text = "", fontSize = vt.fontSize }
                    vt.text = ""
                end)
                """;
        session.send(new PacketClientDownloadDataScNotify(lua));
    }

    public static void sendHideUi(GameSession session, String mode) {
        if (session == null) {
            return;
        }
        String normalized = mode == null ? "toggle" : mode.trim().toLowerCase();
        String lua = buildHideUiHotkeyInstallerLua() + "\n" + buildHideUiActionLua(normalized);
        session.send(new PacketClientDownloadDataScNotify(lua));
    }

    public static String buildWatermarkLua(
            Player player,
            WatermarkConfig wm,
            String customTextOverride,
            Integer customFontSizeOverride) {
        return buildWatermarkCoreLua(player, wm, customTextOverride, customFontSizeOverride)
                + "\n"
                + buildHideUiCoreLua()
                + "\n"
                + buildFrameHookInstallerLua();
    }

    private static String buildWatermarkCoreLua(
            Player player,
            WatermarkConfig wm,
            String customTextOverride,
            Integer customFontSizeOverride) {
        WatermarkConfig cfg = wm != null ? wm : new WatermarkConfig();
        int fontSize = customFontSizeOverride != null
                ? clampFontSize(customFontSizeOverride)
                : clampFontSize(cfg.fontSize);

        String plainText;
        if (customTextOverride != null && !customTextOverride.isBlank()) {
            String normalized = customTextOverride
                    .replace("||", "\n")
                    .replace("\\n", "\n")
                    .replace("<br>", "\n")
                    .replace("<BR>", "\n");
            plainText = applyPlaceholders(normalized, player);
        } else {
            String l1 = applyPlaceholders(cfg.line1Template == null ? "" : cfg.line1Template, player);
            String l2 = applyPlaceholders(cfg.line2Template == null ? "" : cfg.line2Template, player);
            if (!l1.isEmpty() && !l2.isEmpty()) {
                plainText = l1 + "\n" + l2;
            } else {
                plainText = !l1.isEmpty() ? l1 : l2;
            }
        }

        String formatted = cfg.useGradient
                ? applyGradientRichText(plainText, cfg.gradientStartColor, cfg.gradientEndColor)
                : plainText;

        String escaped = escapeLuaString(formatted);
        return "local function __bassaps_apply_wm()\n"
                + "    local vGo = CS.UnityEngine.GameObject.Find(\"VersionText\")\n"
                + "    if vGo == nil then return false end\n"
                + "    local vt = vGo:GetComponent(\"Text\")\n"
                + "    if vt == nil then return false end\n"
                + "    if rawget(_G, \"__BASSAPS_WM_ORIG\") == nil then\n"
                + "        _G.__BASSAPS_WM_ORIG = { text = vt.text, fontSize = vt.fontSize }\n"
                + "    end\n"
                + "    vt.supportRichText = true\n"
                + "    vt.text = \"" + escaped + "\"\n"
                + "    vt.fontSize = " + fontSize + "\n"
                + "    return true\n"
                + "end\n"
                + "_G.__BASSAPS_WM_TARGET = { text = \"" + escaped + "\", fontSize = " + fontSize + " }\n"
                + "_G.__BASSAPS_APPLY_WM = __bassaps_apply_wm\n"
                + "pcall(__bassaps_apply_wm)\n";
    }

    public static String buildHideUiHotkeyInstallerLua() {
        return buildHideUiCoreLua() + "\n" + buildFrameHookInstallerLua();
    }

    /**
     * Hides UI by disabling Canvas and Renderer (ParticleSystemRenderer / MeshRenderer /
     * SpriteRenderer / TrailRenderer / LineRenderer) components inside UIRoot/Page,
     * UIRoot/AbovePage, and GlobalVars.s_Canvas3D — WITHOUT modifying any Unity Camera
     * cullingMask, and WITHOUT hiding GlobalVars.s_UI3DRoot, UIRoot/BelowPage, UIRoot/Dialog,
     * or CutIn/Video/Movie/FrameCapture subtrees so Ultimate character cut-ins and Chat/menu
     * backgrounds never black out. Passing forceAll=true hides all of UIRoot.
     */
    private static String buildHideUiCoreLua() {
        return "pcall(function()\n"
                + "    local UE = CS.UnityEngine\n"
                + "    local function __bassaps_is_protected(comp)\n"
                + "        local ok, res = pcall(function()\n"
                + "            local tr = comp.transform\n"
                + "            local depth = 0\n"
                + "            while tr ~= nil and depth < 14 do\n"
                + "                local nm = string.lower(tostring(tr.name or \"\"))\n"
                + "                if string.find(nm, \"cutin\", 1, true) ~= nil\n"
                + "                    or string.find(nm, \"movie\", 1, true) ~= nil\n"
                + "                    or string.find(nm, \"video\", 1, true) ~= nil\n"
                + "                    or string.find(nm, \"crimana\", 1, true) ~= nil\n"
                + "                    or string.find(nm, \"framecapture\", 1, true) ~= nil\n"
                + "                    or string.find(nm, \"screentransfer\", 1, true) ~= nil\n"
                + "                    or string.find(nm, \"ultraperform\", 1, true) ~= nil\n"
                + "                    or string.find(nm, \"splash\", 1, true) ~= nil then\n"
                + "                    return true\n"
                + "                end\n"
                + "                if nm == \"uiroot\" or nm == \"page\" or nm == \"abovepage\" then break end\n"
                + "                tr = tr.parent\n"
                + "                depth = depth + 1\n"
                + "            end\n"
                + "            return false\n"
                + "        end)\n"
                + "        return ok and res == true\n"
                + "    end\n"
                + "    local function __bassaps_restore_ui()\n"
                + "        local camMasks = rawget(_G, \"__BASSAPS_HIDDEN_CAMERAS\")\n"
                + "        if camMasks ~= nil then\n"
                + "            for i = 1, #camMasks do\n"
                + "                local e = camMasks[i]\n"
                + "                pcall(function() if e ~= nil and e.cam ~= nil then e.cam.cullingMask = e.mask end end)\n"
                + "            end\n"
                + "        end\n"
                + "        _G.__BASSAPS_HIDDEN_CAMERAS = nil\n"
                + "        local hidden = rawget(_G, \"__BASSAPS_HIDDEN_CANVASES\")\n"
                + "        if hidden ~= nil then\n"
                + "            for i = 1, #hidden do\n"
                + "                local c = hidden[i]\n"
                + "                pcall(function() if c ~= nil then c.enabled = true end end)\n"
                + "            end\n"
                + "        end\n"
                + "        _G.__BASSAPS_HIDDEN_CANVASES = nil\n"
                + "        local hiddenR = rawget(_G, \"__BASSAPS_HIDDEN_RENDERERS\")\n"
                + "        if hiddenR ~= nil then\n"
                + "            for i = 1, #hiddenR do\n"
                + "                local r = hiddenR[i]\n"
                + "                pcall(function() if r ~= nil then r.enabled = true end end)\n"
                + "            end\n"
                + "        end\n"
                + "        _G.__BASSAPS_HIDDEN_RENDERERS = nil\n"
                + "        local hiddenG = rawget(_G, \"__BASSAPS_HIDDEN_GRAPHICS\")\n"
                + "        if hiddenG ~= nil then\n"
                + "            for i = 1, #hiddenG do\n"
                + "                local g = hiddenG[i]\n"
                + "                pcall(function() if g ~= nil then g.enabled = true end end)\n"
                + "            end\n"
                + "        end\n"
                + "        _G.__BASSAPS_HIDDEN_GRAPHICS = nil\n"
                + "        _G.__BASSAPS_UI_HIDDEN = false\n"
                + "        _G.__BASSAPS_UI_HUD_ONLY = false\n"
                + "        _G.__BASSAPS_UI_FORCE_ALL = false\n"
                + "        pcall(function()\n"
                + "            local vGo = UE.GameObject.Find(\"VersionText\")\n"
                + "            if vGo ~= nil then\n"
                + "                local vt = vGo:GetComponent(\"Text\")\n"
                + "                if vt ~= nil then vt.enabled = true end\n"
                + "            end\n"
                + "        end)\n"
                + "    end\n"
                + "    local function __bassaps_collect_hide(rootObj, canvasList, rendererList, graphicList, protectCutins)\n"
                + "        if rootObj == nil then return end\n"
                + "        pcall(function()\n"
                + "            local canvases = rootObj:GetComponentsInChildren(typeof(UE.Canvas), true)\n"
                + "            if canvases ~= nil then\n"
                + "                for i = 0, canvases.Length - 1 do\n"
                + "                    local c = canvases[i]\n"
                + "                    if c ~= nil and c.enabled and (not protectCutins or not __bassaps_is_protected(c)) then\n"
                + "                        c.enabled = false\n"
                + "                        canvasList[#canvasList + 1] = c\n"
                + "                    end\n"
                + "                end\n"
                + "            end\n"
                + "        end)\n"
                + "        pcall(function()\n"
                + "            local renderers = rootObj:GetComponentsInChildren(typeof(UE.Renderer), true)\n"
                + "            if renderers ~= nil then\n"
                + "                for i = 0, renderers.Length - 1 do\n"
                + "                    local r = renderers[i]\n"
                + "                    if r ~= nil and r.enabled and (not protectCutins or not __bassaps_is_protected(r)) then\n"
                + "                        r.enabled = false\n"
                + "                        rendererList[#rendererList + 1] = r\n"
                + "                    end\n"
                + "                end\n"
                + "            end\n"
                + "        end)\n"
                + "        if graphicList ~= nil then\n"
                + "            pcall(function()\n"
                + "                local graphics = rootObj:GetComponentsInChildren(typeof(CS.UnityEngine.UI.Graphic), true)\n"
                + "                if graphics ~= nil then\n"
                + "                    for i = 0, graphics.Length - 1 do\n"
                + "                        local g = graphics[i]\n"
                + "                        if g ~= nil and g.enabled and (not protectCutins or not __bassaps_is_protected(g)) then\n"
                + "                            g.enabled = false\n"
                + "                            graphicList[#graphicList + 1] = g\n"
                + "                        end\n"
                + "                    end\n"
                + "                end\n"
                + "            end)\n"
                + "        end\n"
                + "    end\n"
                + "    local function __bassaps_sweep_hide(hudOnly, forceAll)\n"
                + "        local canvasList = rawget(_G, \"__BASSAPS_HIDDEN_CANVASES\")\n"
                + "        local rendererList = rawget(_G, \"__BASSAPS_HIDDEN_RENDERERS\")\n"
                + "        local graphicList = rawget(_G, \"__BASSAPS_HIDDEN_GRAPHICS\")\n"
                + "        if canvasList == nil then canvasList = {}; _G.__BASSAPS_HIDDEN_CANVASES = canvasList end\n"
                + "        if rendererList == nil then rendererList = {}; _G.__BASSAPS_HIDDEN_RENDERERS = rendererList end\n"
                + "        if graphicList == nil then graphicList = {}; _G.__BASSAPS_HIDDEN_GRAPHICS = graphicList end\n"
                + "        local protectCutins = not forceAll\n"
                + "        if not hudOnly then\n"
                + "            pcall(function()\n"
                + "                local c3d = CS.RPG.Client.GlobalVars.s_Canvas3D\n"
                + "                if c3d ~= nil then\n"
                + "                    if c3d.enabled then\n"
                + "                        c3d.enabled = false\n"
                + "                        canvasList[#canvasList + 1] = c3d\n"
                + "                    end\n"
                + "                    __bassaps_collect_hide(c3d.gameObject, canvasList, rendererList, graphicList, protectCutins)\n"
                + "                end\n"
                + "            end)\n"
                + "            pcall(function()\n"
                + "                local bb = CS.RPG.Client.GlobalVars.s_BillboardRoot\n"
                + "                if bb ~= nil and bb.gameObject ~= nil then\n"
                + "                    __bassaps_collect_hide(bb.gameObject, canvasList, rendererList, graphicList, protectCutins)\n"
                + "                end\n"
                + "            end)\n"
                + "            pcall(function()\n"
                + "                local below = UE.GameObject.Find(\"UIRoot/BelowPage\")\n"
                + "                if below ~= nil then\n"
                + "                    __bassaps_collect_hide(below, canvasList, rendererList, graphicList, protectCutins)\n"
                + "                end\n"
                + "            end)\n"
                + "        end\n"
                + "        if forceAll then\n"
                + "            local root = UE.GameObject.Find(\"UIRoot\")\n"
                + "            __bassaps_collect_hide(root, canvasList, rendererList, graphicList, false)\n"
                + "        else\n"
                + "            local page = UE.GameObject.Find(\"UIRoot/Page\")\n"
                + "            if page ~= nil then\n"
                + "                __bassaps_collect_hide(page, canvasList, rendererList, graphicList, protectCutins)\n"
                + "            else\n"
                + "                local root = UE.GameObject.Find(\"UIRoot\")\n"
                + "                __bassaps_collect_hide(root, canvasList, rendererList, graphicList, protectCutins)\n"
                + "            end\n"
                + "            if not hudOnly then\n"
                + "                local above = UE.GameObject.Find(\"UIRoot/AbovePage\")\n"
                + "                if above ~= nil then\n"
                + "                    __bassaps_collect_hide(above, canvasList, rendererList, graphicList, protectCutins)\n"
                + "                end\n"
                + "            end\n"
                + "        end\n"
                + "        if not hudOnly then\n"
                + "            pcall(function()\n"
                + "                local vGo = UE.GameObject.Find(\"VersionText\")\n"
                + "                if vGo ~= nil then\n"
                + "                    local vt = vGo:GetComponent(\"Text\")\n"
                + "                    if vt ~= nil and vt.enabled then vt.enabled = false end\n"
                + "                    local vCanvas = vGo:GetComponentInParent(typeof(UE.Canvas))\n"
                + "                    if vCanvas ~= nil and vCanvas.enabled then\n"
                + "                        local cnm = string.lower(tostring(vCanvas.name or \"\"))\n"
                + "                        if cnm ~= \"uiroot\" and cnm ~= \"page\" and cnm ~= \"dialog\" and cnm ~= \"abovedialog\" then\n"
                + "                            vCanvas.enabled = false\n"
                + "                            canvasList[#canvasList + 1] = vCanvas\n"
                + "                        end\n"
                + "                    end\n"
                + "                    local vParent = vGo.transform and vGo.transform.parent or nil\n"
                + "                    if vParent ~= nil then\n"
                + "                        local pnm = string.lower(tostring(vParent.name or \"\"))\n"
                + "                        if pnm ~= \"uiroot\" and pnm ~= \"abovedialog\" and pnm ~= \"dialog\" and pnm ~= \"page\" then\n"
                + "                            __bassaps_collect_hide(vParent.gameObject, canvasList, rendererList, graphicList, protectCutins)\n"
                + "                        end\n"
                + "                    end\n"
                + "                end\n"
                + "            end)\n"
                + "            pcall(function()\n"
                + "                local aboveDlg = UE.GameObject.Find(\"UIRoot/AboveDialog\")\n"
                + "                if aboveDlg ~= nil and aboveDlg.transform ~= nil then\n"
                + "                    for i = 0, aboveDlg.transform.childCount - 1 do\n"
                + "                        local ch = aboveDlg.transform:GetChild(i)\n"
                + "                        if ch ~= nil then\n"
                + "                            local nm = string.lower(tostring(ch.name or \"\"))\n"
                + "                            if string.find(nm, \"beta\", 1, true) ~= nil\n"
                + "                                or string.find(nm, \"version\", 1, true) ~= nil\n"
                + "                                or string.find(nm, \"watermark\", 1, true) ~= nil\n"
                + "                                or string.find(nm, \"debug\", 1, true) ~= nil\n"
                + "                                or string.find(nm, \"uid\", 1, true) ~= nil\n"
                + "                                or string.find(nm, \"hint\", 1, true) ~= nil\n"
                + "                                or string.find(nm, \"notice\", 1, true) ~= nil\n"
                + "                                or string.find(nm, \"quality\", 1, true) ~= nil\n"
                + "                                or string.find(nm, \"damage\", 1, true) ~= nil\n"
                + "                                or string.find(nm, \"buff\", 1, true) ~= nil\n"
                + "                                or string.find(nm, \"float\", 1, true) ~= nil\n"
                + "                                or string.find(nm, \"battle\", 1, true) ~= nil then\n"
                + "                                __bassaps_collect_hide(ch.gameObject, canvasList, rendererList, graphicList, protectCutins)\n"
                + "                            end\n"
                + "                        end\n"
                + "                    end\n"
                + "                end\n"
                + "            end)\n"
                + "        end\n"
                + "    end\n"
                + "    local function __bassaps_set_ui(hide, hudOnly, forceAll)\n"
                + "        __bassaps_restore_ui()\n"
                + "        if not hide then return end\n"
                + "        _G.__BASSAPS_HIDDEN_CANVASES = {}\n"
                + "        _G.__BASSAPS_HIDDEN_RENDERERS = {}\n"
                + "        _G.__BASSAPS_HIDDEN_GRAPHICS = {}\n"
                + "        _G.__BASSAPS_UI_HUD_ONLY = hudOnly == true\n"
                + "        _G.__BASSAPS_UI_FORCE_ALL = forceAll == true\n"
                + "        _G.__BASSAPS_UI_HIDDEN = true\n"
                + "        __bassaps_sweep_hide(hudOnly == true, forceAll == true)\n"
                + "    end\n"
                + "    _G.__BASSAPS_SWEEP_HIDE = __bassaps_sweep_hide\n"
                + "    _G.__BASSAPS_SET_UI = __bassaps_set_ui\n"
                + "    local function __bassaps_format_bot_text(s)\n"
                + "        local trimmed = string.match(s, \"^%s*(.-)%s*$\") or s\n"
                + "        if trimmed == \"BASSAPS\" then\n"
                + "            return \"<color=#38BDF8><b>B</b></color><color=#52AEF0><b>A</b></color><color=#6C9FE8><b>S</b></color><color=#8690DD><b>S</b></color><color=#A082CE><b>A</b></color><color=#B678BD><b>P</b></color><color=#C673AA><b>S</b></color>\"\n"
                + "        end\n"
                + "        if string.find(s, \"【\", 1, true) == nil and string.find(s, \"・/\", 1, true) == nil and string.find(s, \"『\", 1, true) == nil then\n"
                + "            return nil\n"
                + "        end\n"
                + "        local out = s\n"
                + "        out = string.gsub(out, \"%s+【\", \"\\n【\")\n"
                + "        out = string.gsub(out, \"%s+・/\", \"\\n・/\")\n"
                + "        out = string.gsub(out, \"(【BASSAPS.-】)\", \"<color=#0284C7><b>%1</b></color>\")\n"
                + "        out = string.gsub(out, \"(【[^B].-】)\", \"<color=#7C3AED><b>%1</b></color>\")\n"
                + "        out = string.gsub(out, \"・(/[%w_%-]+)\", \"・<color=#0284C7><b>%1</b></color>\")\n"
                + "        out = string.gsub(out, \"／ (/[%w_%-]+)\", \"／ <color=#0284C7><b>%1</b></color>\")\n"
                + "        out = string.gsub(out, \"(『.-』)\", \"<color=#B45309><b>%1</b></color>\")\n"
                + "        if out == s then return nil end\n"
                + "        return out\n"
                + "    end\n"
                + "    local function __bassaps_style_chat()\n"
                + "        if rawget(_G, \"__BASSAPS_UI_HIDDEN\") == true then return end\n"
                + "        local textType = nil\n"
                + "        pcall(function() textType = typeof(CS.UnityEngine.UI.Text) end)\n"
                + "        if textType == nil then pcall(function() textType = typeof(CS.RPG.Client.LocalizedText) end) end\n"
                + "        if textType == nil then return end\n"
                + "        local roots = { \"UIRoot/Page\", \"UIRoot/Dialog\", \"UIRoot/AbovePage\" }\n"
                + "        for ri = 1, #roots do\n"
                + "            local rObj = UE.GameObject.Find(roots[ri])\n"
                + "            if rObj ~= nil then\n"
                + "                local texts = rObj:GetComponentsInChildren(textType, false)\n"
                + "                if texts ~= nil then\n"
                + "                    for i = 0, texts.Length - 1 do\n"
                + "                        local t = texts[i]\n"
                + "                        if t ~= nil and t.enabled then\n"
                + "                            local okS, cur = pcall(function() return t.text end)\n"
                + "                            if okS and cur ~= nil and #cur > 0 and string.find(cur, \"<color=\", 1, true) == nil then\n"
                + "                                local styled = __bassaps_format_bot_text(cur)\n"
                + "                                if styled ~= nil then\n"
                + "                                    pcall(function()\n"
                + "                                        t.supportRichText = true\n"
                + "                                        t.text = styled\n"
                + "                                        if t.rectTransform ~= nil then\n"
                + "                                            CS.UnityEngine.UI.LayoutRebuilder.ForceRebuildLayoutImmediate(t.rectTransform)\n"
                + "                                            if t.rectTransform.parent ~= nil then\n"
                + "                                                CS.UnityEngine.UI.LayoutRebuilder.ForceRebuildLayoutImmediate(t.rectTransform.parent)\n"
                + "                                            end\n"
                + "                                        end\n"
                + "                                    end)\n"
                + "                                end\n"
                + "                            end\n"
                + "                        end\n"
                + "                    end\n"
                + "                end\n"
                + "            end\n"
                + "        end\n"
                + "    end\n"
                + "    _G.__BASSAPS_STYLE_CHAT = __bassaps_style_chat\n"
                + "end)\n";
    }

    /**
     * Installs a zero-dependency per-frame tick using native XLua DelegateBridge callbacks
     * (UnityEngine.Application.onBeforeRender [UnityAction] and RPG.Client.CoroutineUtils.InvokeUntil [Func<bool>]),
     * deduplicated per frame via Time.frameCount. Handles F10 HideUI toggle, sweeps newly spawned
     * battle UI/glow Renderers while HideUI is active, and keeps the VersionText watermark applied
     * across login/scene transitions without requiring xlua.util.
     */
    public static String buildFrameHookInstallerLua() {
        return "pcall(function()\n"
                + "    local UE = CS.UnityEngine\n"
                + "    _G.__BASSAPS_TICK = function()\n"
                + "        local fc = 0\n"
                + "        local okFc, valFc = pcall(function() return UE.Time.frameCount end)\n"
                + "        if okFc and valFc ~= nil then\n"
                + "            fc = valFc\n"
                + "            if rawget(_G, \"__BASSAPS_LAST_FRAME\") == fc then return end\n"
                + "            _G.__BASSAPS_LAST_FRAME = fc\n"
                + "        end\n"
                + "        pcall(function()\n"
                + "            local pressed = false\n"
                + "            local okK, resK = pcall(function() return UE.Input.GetKeyDown(UE.KeyCode.F10) end)\n"
                + "            if okK then\n"
                + "                pressed = resK == true\n"
                + "            else\n"
                + "                local okS, resS = pcall(function() return UE.Input.GetKeyDown(\"f10\") end)\n"
                + "                if okS and resS == true then pressed = true end\n"
                + "            end\n"
                + "            if pressed then\n"
                + "                local cur = rawget(_G, \"__BASSAPS_UI_HIDDEN\") == true\n"
                + "                local fn = rawget(_G, \"__BASSAPS_SET_UI\")\n"
                + "                if fn ~= nil then fn(not cur, false, false) end\n"
                + "            end\n"
                + "        end)\n"
                + "        if rawget(_G, \"__BASSAPS_UI_HIDDEN\") == true and (fc % 5) == 0 then\n"
                + "            local sweep = rawget(_G, \"__BASSAPS_SWEEP_HIDE\")\n"
                + "            if sweep ~= nil then pcall(sweep, rawget(_G, \"__BASSAPS_UI_HUD_ONLY\") == true, rawget(_G, \"__BASSAPS_UI_FORCE_ALL\") == true) end\n"
                + "        end\n"
                + "        if (fc % 20) == 0 then\n"
                + "            local styleChat = rawget(_G, \"__BASSAPS_STYLE_CHAT\")\n"
                + "            if styleChat ~= nil then pcall(styleChat) end\n"
                + "        end\n"
                + "        if (fc % 30) == 0 then\n"
                + "            local target = rawget(_G, \"__BASSAPS_WM_TARGET\")\n"
                + "            if target ~= nil then\n"
                + "                pcall(function()\n"
                + "                    local vGo = UE.GameObject.Find(\"VersionText\")\n"
                + "                    if vGo == nil then return end\n"
                + "                    local vt = vGo:GetComponent(\"Text\")\n"
                + "                    if vt == nil then return end\n"
                + "                    if rawget(_G, \"__BASSAPS_WM_ORIG\") == nil then\n"
                + "                        _G.__BASSAPS_WM_ORIG = { text = vt.text, fontSize = vt.fontSize }\n"
                + "                    end\n"
                + "                    if vt.text ~= target.text or vt.fontSize ~= target.fontSize then\n"
                + "                        vt.supportRichText = true\n"
                + "                        vt.text = target.text\n"
                + "                        vt.fontSize = target.fontSize\n"
                + "                    end\n"
                + "                end)\n"
                + "            end\n"
                + "        end\n"
                + "        local tkTick = rawget(_G, \"__BASSAPS_TOOLKIT_TICK\")\n"
                + "        if tkTick ~= nil then pcall(tkTick, fc) end\n"
                + "        local cmTick = rawget(_G, \"__BASSAPS_COMBAT_TICK\")\n"
                + "        if cmTick ~= nil then pcall(cmTick, fc) end\n"
                + "    end\n"
                + "    if not rawget(_G, \"__BASSAPS_ONRENDER_HOOKED\") then\n"
                + "        local trampoline = function()\n"
                + "            local t = rawget(_G, \"__BASSAPS_TICK\")\n"
                + "            if t ~= nil then pcall(t) end\n"
                + "        end\n"
                + "        local ok1 = pcall(function() UE.Application.onBeforeRender('+', trampoline) end)\n"
                + "        if not ok1 then\n"
                + "            ok1 = pcall(function() UE.Application.add_onBeforeRender(trampoline) end)\n"
                + "        end\n"
                + "        if ok1 then _G.__BASSAPS_ONRENDER_HOOKED = true end\n"
                + "    end\n"
                + "    if not rawget(_G, \"__BASSAPS_CORO_HOOKED\") then\n"
                + "        local ok2 = pcall(function()\n"
                + "            CS.RPG.Client.CoroutineUtils.InvokeUntil(\n"
                + "                function() end,\n"
                + "                function()\n"
                + "                    local t = rawget(_G, \"__BASSAPS_TICK\")\n"
                + "                    if t ~= nil then pcall(t) end\n"
                + "                    return false\n"
                + "                end,\n"
                + "                nil\n"
                + "            )\n"
                + "        end)\n"
                + "        if ok2 then _G.__BASSAPS_CORO_HOOKED = true end\n"
                + "    end\n"
                + "end)\n";
    }

    public static String buildHideUiActionLua(String mode) {
        return switch (mode) {
            case "on", "hide", "true", "1" ->
                    "pcall(function() local fn = rawget(_G, \"__BASSAPS_SET_UI\"); if fn ~= nil then fn(true, false, false) end end)\n";
            case "all", "full" ->
                    "pcall(function() local fn = rawget(_G, \"__BASSAPS_SET_UI\"); if fn ~= nil then fn(true, false, true) end end)\n";
            case "hud", "page" ->
                    "pcall(function() local fn = rawget(_G, \"__BASSAPS_SET_UI\"); if fn ~= nil then fn(true, true, false) end end)\n";
            case "off", "show", "false", "0", "reset" ->
                    "pcall(function() local fn = rawget(_G, \"__BASSAPS_SET_UI\"); if fn ~= nil then fn(false, false, false) end end)\n";
            default ->
                    "pcall(function() local cur = rawget(_G, \"__BASSAPS_UI_HIDDEN\") == true; local fn = rawget(_G, \"__BASSAPS_SET_UI\"); if fn ~= nil then fn(not cur, false, false) end end)\n";
        };
    }

    public static String applyPlaceholders(String template, Player player) {
        String nickname = (player != null && player.getName() != null && !player.getName().isBlank())
                ? player.getName() : "Trailblazer";
        String uid = player != null ? Integer.toString(player.getUid()) : "0";
        String serverName = (LunarCore.getConfig() != null && LunarCore.getConfig().getGameServer() != null
                && LunarCore.getConfig().getGameServer().getName() != null)
                ? LunarCore.getConfig().getGameServer().getName() : "bassaps";
        String serverId = (LunarCore.getConfig() != null && LunarCore.getConfig().getGameServer() != null
                && LunarCore.getConfig().getGameServer().getId() != null)
                ? LunarCore.getConfig().getGameServer().getId() : "bassaps";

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
