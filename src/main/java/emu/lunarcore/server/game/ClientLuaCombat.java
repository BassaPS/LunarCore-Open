package emu.lunarcore.server.game;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import emu.lunarcore.game.combat.CombatAnalyticsData;
import emu.lunarcore.game.combat.CombatAnalyticsData.AvatarDamageRecord;
import emu.lunarcore.game.combat.CombatAnalyticsData.CombatReport;
import emu.lunarcore.game.combat.CombatAnalyticsData.RoundDamageRecord;
import emu.lunarcore.game.combat.CombatAnalyticsData.TeamMemberSnapshot;
import emu.lunarcore.game.combat.CombatAnalyticsManager;
import emu.lunarcore.game.combat.CombatSandboxConfig;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.packet.send.PacketClientDownloadDataScNotify;

/**
 * Server-driven XLua Turn-Based Combat Analytics, Infinite-HP Sandbag, Interactive Tablet & Command GUI:
 *  1. Part 1 (buildCombatCoreLua): Slim right-middle Enemy Monitor (F11), Infinite-HP auto-refill (500M FixPoint-safe pool),
 *     safe delayed /sim enemy stat overrides, passive per-round tracker, and direct server command sender (ChatModule UID 99).
 *  2. Part 2 (buildCombatTabletUiLua): 5-Tab Interactive Tablet UI (F12 / auto-opens cleanly after battle returns to field):
 *     Tab 1: 戦闘サマリー, Tab 2: スキル・ラウンド別, Tab 3: 5編成保存/比較 (with 1-click Save/Delete/Compare)
 *  3. Part 3 (buildCombatCommandGuiLua):
 *     Tab 4: 検証エネミー作成 (/sim visual builder including ∞ 無限HP, count, Lv, ATK, res, weak, SPD, toughness, arena/spawn)
 *     Tab 5: コマンドGUI (1-click server commands: heal/energy/refill/maxavatar/craft/jade/stamina/gacha/memoir/tools)
 */
public final class ClientLuaCombat {
    private ClientLuaCombat() {}

    /** Sends all 3 compact combat & command GUI Lua chunks (called once on login). */
    public static void sendCombatModule(GameSession session) {
        if (session == null) return;
        session.send(new PacketClientDownloadDataScNotify(ClientLuaToolkit.compactLua(buildCombatCoreLua())));
        session.send(new PacketClientDownloadDataScNotify(ClientLuaToolkit.compactLua(buildCombatTabletUiLua())));
        session.send(new PacketClientDownloadDataScNotify(ClientLuaToolkit.compactLua(buildCombatCommandGuiLua())));
    }

    /** Toggles the slim in-battle Enemy Real-Stats Monitor (F11). */
    public static void sendMonitorToggle(GameSession session, boolean enabled) {
        if (session == null) return;
        String lua = "pcall(function()\n"
                + "  local cm = rawget(_G, '__BASSAPS_COMBAT')\n"
                + "  if cm ~= nil and cm.setMonitorEnabled ~= nil then cm.setMonitorEnabled(" + (enabled ? "true" : "false") + ") end\n"
                + "end)\n";
        session.send(new PacketClientDownloadDataScNotify(lua));
    }

    /** Lightweight battle-start context push (single tiny packet, sent 350ms after battle entry packet). */
    public static void sendBattleContext(GameSession session, Player player, boolean monitorEnabled, CombatSandboxConfig sandboxCfg) {
        if (session == null || player == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append("pcall(function()\n");
        sb.append("  local cm = rawget(_G, '__BASSAPS_COMBAT')\n");
        sb.append("  if cm == nil then return end\n");
        sb.append("  cm.setMonitorEnabled(").append(monitorEnabled ? "true" : "false").append(")\n");

        sb.append("  cm.setAvatarNames({");
        var lineup = player.getLineupManager() != null ? player.getCurrentLineup() : null;
        if (lineup != null) {
            boolean first = true;
            for (int avId : lineup.getAvatars()) {
                if (!first) sb.append(",");
                first = false;
                String jp = CombatAnalyticsManager.resolveAvatarName(avId);
                sb.append("[").append(avId).append("]=\"").append(ClientLuaService.escapeLuaString(jp)).append("\"");
            }
        }
        sb.append("})\n");

        if (sandboxCfg != null) {
            sb.append("  cm.setSandboxConfig({\n");
            sb.append("    active = true,\n");
            sb.append("    infiniteHp = ").append(sandboxCfg.infiniteHp ? "true" : "false").append(",\n");
            sb.append("    roundsLimit = ").append(sandboxCfg.roundsLimit).append(",\n");
            sb.append("    hpOverride = ").append(sandboxCfg.hpOverride).append(",\n");
            sb.append(String.format(Locale.US, "    hpMul = %.4f,\n", sandboxCfg.hpMultiplier));
            sb.append(String.format(Locale.US, "    atkMul = %.4f,\n", sandboxCfg.atkMultiplier));
            sb.append(String.format(Locale.US, "    defOverride = %.2f,\n", sandboxCfg.defOverride));
            sb.append(String.format(Locale.US, "    spdOverride = %.2f,\n", sandboxCfg.speedOverride));
            sb.append(String.format(Locale.US, "    toughOverride = %.2f,\n", sandboxCfg.toughnessOverride));
            sb.append("    weakMask = ").append(sandboxCfg.weaknessMask).append(",\n");
            sb.append("    res = {");
            boolean first = true;
            for (Map.Entry<String, Double> e : sandboxCfg.resOverrides.entrySet()) {
                if (!first) sb.append(",");
                first = false;
                sb.append("[\"").append(ClientLuaService.escapeLuaString(e.getKey())).append("\"]=")
                        .append(String.format(Locale.US, "%.4f", e.getValue()));
            }
            sb.append("}\n  })\n");
        } else {
            sb.append("  cm.setSandboxConfig(nil)\n");
        }
        sb.append("end)\n");
        session.send(new PacketClientDownloadDataScNotify(ClientLuaToolkit.compactLua(sb.toString())));
    }

    /** Syncs latest report, all 5 saved slots, and /sim config into the client Tablet UI. */
    public static void sendTabletSync(GameSession session, Player player, boolean autoOpenAfterBattle) {
        if (session == null || player == null) return;
        CombatAnalyticsManager mgr = player.getCombatAnalyticsManager();
        CombatAnalyticsData data = mgr.getData();
        CombatSandboxConfig simCfg = mgr.getSandboxConfig();

        StringBuilder sb = new StringBuilder();
        sb.append("pcall(function()\n");
        sb.append("  local cm = rawget(_G, '__BASSAPS_COMBAT')\n");
        sb.append("  if cm == nil or cm.syncServerData == nil then return end\n");
        sb.append("  cm.syncServerData({\n");
        sb.append("    monitorEnabled = ").append(data.hudEnabled ? "true" : "false").append(",\n");
        sb.append("    autoOpen = ").append(data.tabletAutoOpen ? "true" : "false").append(",\n");
        sb.append("    simDesc = \"").append(ClientLuaService.escapeLuaString(simCfg.describe())).append("\",\n");
        sb.append("    simPreset = \"").append(ClientLuaService.escapeLuaString(simCfg.presetName)).append("\",\n");
        sb.append("    simLevel = ").append(simCfg.level).append(",\n");
        sb.append("    simRounds = ").append(simCfg.roundsLimit).append(",\n");
        sb.append("    simInf = ").append(simCfg.infiniteHp ? "true" : "false").append(",\n");
        sb.append("    simCount = ").append(simCfg.totalEnemyCount()).append(",\n");
        sb.append("    simWaves = ").append(simCfg.waves.size()).append(",\n");
        sb.append("    simArmed = ").append(simCfg.armed ? "true" : "false").append(",\n");
        sb.append("    last = ");
        appendReportLua(sb, data.lastReport);
        sb.append(",\n    slots = {");
        for (int i = 1; i <= CombatAnalyticsData.MAX_SLOTS; i++) {
            CombatReport r = data.savedSlots.get(i);
            if (r != null) {
                sb.append("[").append(i).append("]=");
                appendReportLua(sb, r);
                sb.append(",");
            }
        }
        sb.append("}\n  }, ").append(autoOpenAfterBattle ? "true" : "false").append(")\n");
        sb.append("end)\n");
        session.send(new PacketClientDownloadDataScNotify(ClientLuaToolkit.compactLua(sb.toString())));
    }

    /** Ensures combat modules are loaded, syncs fresh DB data, and opens/closes the Tablet UI (optional initial tab 1..5). */
    public static void sendTabletOpen(GameSession session, Player player, boolean open) {
        sendTabletOpen(session, player, open, 0);
    }

    public static void sendTabletOpen(GameSession session, Player player, boolean open, int tabIndex) {
        if (session == null || player == null) return;
        sendCombatModule(session);
        session.send(new PacketClientDownloadDataScNotify(ClientLuaToolkit.compactLua(ClientLuaService.buildFrameHookInstallerLua())));
        sendTabletSync(session, player, false);
        StringBuilder lua = new StringBuilder("pcall(function()\n  local cm = rawget(_G, '__BASSAPS_COMBAT')\n  if cm == nil then return end\n");
        if (tabIndex >= 1 && tabIndex <= 5) {
            lua.append("  cm.tabIdx = ").append(tabIndex).append("\n");
        }
        lua.append("  if cm.setTabletOpen ~= nil then cm.setTabletOpen(").append(open ? "true" : "false").append(") end\nend)\n");
        session.send(new PacketClientDownloadDataScNotify(lua.toString()));
    }

    private static void appendReportLua(StringBuilder sb, CombatReport r) {
        if (r == null) {
            sb.append("nil");
            return;
        }
        sb.append("{");
        sb.append("label=\"").append(ClientLuaService.escapeLuaString(r.label != null ? r.label : "")).append("\",");
        sb.append("endStatus=\"").append(ClientLuaService.escapeLuaString(r.endStatus != null ? r.endStatus : "WIN")).append("\",");
        sb.append("scenario=\"").append(ClientLuaService.escapeLuaString(r.scenarioSummary != null ? r.scenarioSummary : "")).append("\",");
        sb.append("rounds=").append(r.roundsElapsed).append(",");
        sb.append("roundsLimit=").append(r.roundsLimit).append(",");
        sb.append(String.format(Locale.US, "av=%.1f,", r.totalActionValue));
        sb.append(String.format(Locale.US, "total=%.0f,", r.totalDamage));
        sb.append(String.format(Locale.US, "dmgPerR=%.0f,", r.dmgPerRound));
        sb.append(String.format(Locale.US, "dpav=%.0f,", r.dpav));

        sb.append("team={");
        for (TeamMemberSnapshot t : r.team) {
            sb.append("{id=").append(t.avatarId)
                    .append(",name=\"").append(ClientLuaService.escapeLuaString(t.name)).append("\"")
                    .append(",lv=").append(t.level)
                    .append(",e=").append(t.eidolon).append("},");
        }
        sb.append("},");

        sb.append("avatars={");
        for (AvatarDamageRecord a : r.avatars) {
            sb.append("{id=").append(a.avatarId)
                    .append(",name=\"").append(ClientLuaService.escapeLuaString(a.name)).append("\"")
                    .append(",lv=").append(a.level)
                    .append(",e=").append(a.eidolon)
                    .append(String.format(Locale.US, ",dmg=%.0f,pct=%.1f,brk=%.0f", a.totalDamage, a.sharePercent, a.totalBreakDamage))
                    .append(",skills={");
            List<Map.Entry<String, Double>> sortedSkills = a.damageBySkillType.entrySet().stream()
                    .sorted(Comparator.comparingDouble((Map.Entry<String, Double> e) -> e.getValue()).reversed())
                    .toList();
            for (var e : sortedSkills) {
                double maxHit = a.maxHitBySkillType.getOrDefault(e.getKey(), 0.0);
                int uses = a.skillUseCounts.getOrDefault(e.getKey(), 0);
                sb.append("{k=\"").append(ClientLuaService.escapeLuaString(e.getKey())).append("\"")
                        .append(String.format(Locale.US, ",v=%.0f,max=%.0f,cnt=%d},", e.getValue(), maxHit, uses));
            }
            sb.append("}},");
        }
        sb.append("},");

        sb.append("roundList={");
        for (RoundDamageRecord rd : r.rounds) {
            sb.append(String.format(Locale.US, "{r=%d,dmg=%.0f,av=%.1f},", rd.roundIndex, rd.roundDamage, rd.roundAv));
        }
        sb.append("}}");
    }

    /** Part 1: Lightweight battle tracker, Infinite-HP engine, slim Enemy Monitor (F11), and direct server command sender. */
    public static String buildCombatCoreLua() {
        return """
                pcall(function()
                    local UE, UI, GC = CS.UnityEngine, CS.UnityEngine.UI, CS.RPG.GameCore
                    local INF_POOL = 500000000
                    local cm = rawget(_G, "__BASSAPS_COMBAT")
                    if cm == nil then
                        cm = {
                            monitorEnabled = true,
                            autoOpen = true,
                            tabletOpen = false,
                            pendingAutoOpen = false,
                            postBattleWait = 0,
                            wasInBattle = false,
                            avNames = {},
                            simCfg = nil,
                            battleId = 0,
                            toastText = "",
                            ui = {},
                            st = {},
                            srv = { last = nil, slots = {}, simDesc = "", simPreset = "dummy", simLevel = 90, simRounds = 5, simInf = false, simCount = 1, simWaves = 1, simArmed = false },
                            liveRoundSnapshot = {}
                        }
                        _G.__BASSAPS_COMBAT = cm
                    end

                    local function resetBattleState(bid)
                        cm.battleId = bid or 0
                        cm.st = {
                            prevHp = {},
                            patched = {},
                            infTaken = {},
                            avDmg = {},
                            avBrk = {},
                            avSkill = {},
                            roundDmg = {},
                            roundAv = {},
                            prevEngTotal = 0,
                            engTotal = 0,
                            accumAvBase = 0,
                            prevWaveAv = 0,
                            maxRound = 1,
                            lastAv = 0,
                            battleFrames = 0,
                            lastUiTick = 0
                        }
                    end
                    if cm.st == nil or cm.st.prevHp == nil then resetBattleState(0) end

                    local function isAlive(obj)
                        if obj == nil then return false end
                        local ok, res = pcall(function() return obj ~= nil and not obj:Equals(nil) end)
                        return ok and res == true
                    end
                    cm._isAlive = isAlive

                    local function keyDown(kc, name)
                        local ok, res = pcall(function() return UE.Input.GetKeyDown(kc) end)
                        if ok then return res == true end
                        local ok2, res2 = pcall(function() return UE.Input.GetKeyDown(name) end)
                        return ok2 and res2 == true
                    end
                    cm._keyDown = keyDown

                    local function fpNum(v)
                        if v == nil then return 0 end
                        local t = type(v)
                        if t == "number" then return v end
                        local ok, n = pcall(function() return v:ToFloat() end)
                        if ok and type(n) == "number" then return n end
                        local ok2, n2 = pcall(function() return tonumber(tostring(v)) end)
                        if ok2 and type(n2) == "number" then return n2 end
                        return 0
                    end

                    local function toFp(val)
                        if val == nil then return nil end
                        local s, iv = tostring(val), math.floor(val)
                        local ok, fp = pcall(function() return GC.FixPoint.Parse(s) end)
                        if ok and fp ~= nil then return fp end
                        ok, fp = pcall(function() return GC.FixPoint(iv) end)
                        if ok and fp ~= nil then return fp end
                        ok, fp = pcall(function() return GC.FixPoint.op_Implicit(iv) end)
                        if ok and fp ~= nil then return fp end
                        ok, fp = pcall(function() return GC.FixPoint.op_Explicit(val) end)
                        if ok and fp ~= nil then return fp end
                        return nil
                    end

                    local function getModCtx()
                        local ok, v = pcall(function() return CS.CHMCAGBDPJH.HGLIFJGHADE end)
                        if ok and v ~= nil then return v end
                        ok, v = pcall(function() return CS.CHMCAGBDPJH() end)
                        if ok and v ~= nil then return v end
                        return nil
                    end

                    local function setEnemyCurrentHp(ac, targetHp)
                        local fpHp, ctx = toFp(math.floor(targetHp)), getModCtx()
                        if fpHp == nil or ctx == nil then return false end
                        local ok1 = pcall(function() ac:DirectChangeHP(GC.PropertyModifyFunction.Set, fpHp, ctx, GC.AntiLockHPStrength.Normal) end)
                        local ok2 = pcall(function() ac:ModifyProperty(GC.AbilityProperty.CurrentHP, GC.PropertyModifyFunction.Set, fpHp, ctx) end)
                        return ok1 or ok2
                    end

                    local function fmtNum(n)
                        if n == nil then return "0" end
                        local sign, v = (n < 0 and "-" or ""), math.floor(math.abs(n) + 0.5)
                        if v >= 100000000 then return sign .. string.format("%.2f億", v / 100000000) end
                        local out = tostring(v):reverse():gsub("(%d%d%d)", "%1,"):reverse()
                        if out:sub(1, 1) == "," then out = out:sub(2) end
                        return sign .. out
                    end
                    cm._fmtNum = fmtNum

                    local function getFont()
                        if isAlive(cm.ui.font) then return cm.ui.font end
                        pcall(function()
                            local vGo = UE.GameObject.Find("VersionText")
                            if isAlive(vGo) then
                                local vt = vGo:GetComponent("Text")
                                if vt ~= nil and vt.font ~= nil then cm.ui.font = vt.font end
                            end
                        end)
                        if not isAlive(cm.ui.font) then
                            pcall(function() cm.ui.font = UE.Resources.GetBuiltinResource(typeof(UE.Font), "Arial.ttf") end)
                        end
                        return cm.ui.font
                    end
                    cm._getFont = getFont

                    -- Direct server command execution via native ChatModule -> ChatContactFriend(99) (BassaPS server bot)
                    function cm.execCmd(cmdStr, closeAfter, silent)
                        if cmdStr == nil or cmdStr == "" then return false end
                        if not silent then pcall(function() UE.GUIUtility.systemCopyBuffer = cmdStr end) end
                        local sent = false
                        pcall(function()
                            local RC, contact = CS.RPG.Client, nil
                            local mm = RC.GlobalVars.s_ModuleManager
                            if mm ~= nil and mm.ChatModule ~= nil then
                                local chatMod = mm.ChatModule
                                local okL, list = pcall(function() return chatMod:GetAllContacts() end)
                                if okL and list ~= nil then
                                    for i = 0, (list.Count or 0) - 1 do
                                        local c = list[i]
                                        if c ~= nil then
                                            local okId, cid = pcall(function() return c.Identity.ID end)
                                            if okId and cid == 99 then contact = c; break end
                                        end
                                    end
                                end
                                if contact == nil then
                                    pcall(function() chatMod:SafeAddContactPrivate(99) end)
                                    local okL2, list2 = pcall(function() return chatMod:GetAllContacts() end)
                                    if okL2 and list2 ~= nil then
                                        for i = 0, (list2.Count or 0) - 1 do
                                            local c = list2[i]
                                            if c ~= nil then
                                                local okId, cid = pcall(function() return c.Identity.ID end)
                                                if okId and cid == 99 then contact = c; break end
                                            end
                                        end
                                    end
                                end
                            end
                            if contact == nil then pcall(function() contact = RC.ChatContactFriend.Create(99) end) end
                            if contact ~= nil then
                                local bt = nil
                                pcall(function() bt = RC.MessageContentBlock.BlockType.PlainText end)
                                if bt == nil then pcall(function() bt = CS.System.Enum.ToObject(typeof(RC.MessageContentBlock.BlockType), 1) end) end
                                if bt ~= nil then contact:SendMessage(bt, cmdStr); sent = true end
                            end
                        end)
                        if not silent then
                            cm.toastText = sent and ("<color=#34D399>✓ 送信完了:</color> " .. cmdStr) or ("<color=#FDE047>コピー済み(Ctrl+V):</color> " .. cmdStr)
                            if isAlive(cm.ui.toastTxt) then pcall(function() cm.ui.toastTxt.text = cm.toastText end) end
                        end
                        if closeAfter == true and cm.setTabletOpen ~= nil then cm.setTabletOpen(false) end
                        return sent
                    end

                    local function mkMonBox(parent, name, ax, ay, px, py, w, h, bgA, lineCol, fsize, align)
                        local go = UE.GameObject(name)
                        go.transform:SetParent(parent.transform, false)
                        local rt = go:AddComponent(typeof(UE.RectTransform))
                        rt.anchorMin = UE.Vector2(ax, ay); rt.anchorMax = UE.Vector2(ax, ay); rt.pivot = UE.Vector2(ax, ay)
                        rt.anchoredPosition = UE.Vector2(px, py); rt.sizeDelta = UE.Vector2(w, h)
                        local img = go:AddComponent(typeof(UI.Image))
                        img.color = UE.Color(0.04, 0.07, 0.13, bgA); img.raycastTarget = false

                        local bar = UE.GameObject("TopLine")
                        bar.transform:SetParent(go.transform, false)
                        local brt = bar:AddComponent(typeof(UE.RectTransform))
                        brt.anchorMin = UE.Vector2(0, 1); brt.anchorMax = UE.Vector2(1, 1); brt.pivot = UE.Vector2(0.5, 1)
                        brt.sizeDelta = UE.Vector2(0, 2)
                        local bimg = bar:AddComponent(typeof(UI.Image))
                        bimg.color = lineCol; bimg.raycastTarget = false

                        local tgo = UE.GameObject("Txt")
                        tgo.transform:SetParent(go.transform, false)
                        local trt = tgo:AddComponent(typeof(UE.RectTransform))
                        trt.anchorMin = UE.Vector2(0, 0); trt.anchorMax = UE.Vector2(1, 1)
                        trt.offsetMin = UE.Vector2(10, 4); trt.offsetMax = UE.Vector2(-10, -6)
                        local txt = tgo:AddComponent(typeof(UI.Text))
                        txt.font = getFont(); txt.fontSize = fsize; txt.supportRichText = true
                        txt.alignment = align
                        txt.horizontalOverflow = UE.HorizontalWrapMode.Wrap
                        txt.verticalOverflow = UE.VerticalWrapMode.Overflow
                        txt.color = UE.Color(0.96, 0.98, 1.0, 1.0); txt.raycastTarget = false
                        return go, rt, txt, bimg
                    end

                    local function ensureMonitorUi()
                        if isAlive(cm.ui.monCanvas) then return true end
                        local ok = pcall(function()
                            local old = UE.GameObject.Find("__BASSAPS_ENEMY_MON")
                            if old ~= nil then UE.Object.Destroy(old) end
                            local cgo = UE.GameObject("__BASSAPS_ENEMY_MON")
                            UE.Object.DontDestroyOnLoad(cgo)
                            local cv = cgo:AddComponent(typeof(UE.Canvas))
                            cv.renderMode = UE.RenderMode.ScreenSpaceOverlay
                            cv.sortingOrder = 28500
                            local sc = cgo:AddComponent(typeof(UI.CanvasScaler))
                            sc.uiScaleMode = UI.CanvasScaler.ScaleMode.ScaleWithScreenSize
                            sc.referenceResolution = UE.Vector2(1920, 1080)
                            sc.matchWidthOrHeight = 0.5
                            local cg = cgo:AddComponent(typeof(UE.CanvasGroup))
                            cg.blocksRaycasts = false; cg.interactable = false

                            local _, rt, txt = mkMonBox(cgo, "EnemyMonitorPanel", 1, 0.55, -14, 0, 360, 290, 0.74,
                                UE.Color(0.96, 0.45, 0.45, 0.9), 14, UE.TextAnchor.UpperLeft)
                            local rgo, _, rtxt, rlimg = mkMonBox(cgo, "RoundBannerPanel", 0.5, 1, 0, -12, 560, 62, 0.80,
                                UE.Color(0.22, 0.74, 0.97, 0.95), 15, UE.TextAnchor.MiddleCenter)

                            cm.ui.monCanvas = cgo; cm.ui.monRt = rt; cm.ui.monTxt = txt
                            cm.ui.roundGo = rgo; cm.ui.roundTxt = rtxt; cm.ui.roundLine = rlimg
                            cgo:SetActive(false)
                        end)
                        return ok and isAlive(cm.ui.monCanvas)
                    end

                    local function setMonitorVisible(vis)
                        if isAlive(cm.ui.monCanvas) then
                            pcall(function()
                                if cm.ui.monCanvas.activeSelf ~= vis then cm.ui.monCanvas:SetActive(vis) end
                            end)
                        end
                    end

                    function cm.setMonitorEnabled(v)
                        cm.monitorEnabled = v == true
                        if not cm.monitorEnabled then setMonitorVisible(false) end
                    end
                    function cm.setEnabled(v) cm.setMonitorEnabled(v) end
                    function cm.setAvatarNames(t) cm.avNames = t or {} end
                    function cm.setSandboxConfig(cfg)
                        cm.simCfg = cfg
                        if cm.st ~= nil then cm.st.patched = {} end
                    end

                    function cm.syncServerData(payload, triggerAutoOpen)
                        if payload ~= nil then
                            cm.srv = payload
                            if payload.monitorEnabled ~= nil then cm.monitorEnabled = payload.monitorEnabled == true end
                            if payload.autoOpen ~= nil then cm.autoOpen = payload.autoOpen == true end
                            if (cm.srv.last == nil or (cm.srv.last.total or 0) <= 0) and cm.liveLastReport ~= nil and (cm.liveLastReport.total or 0) > 0 then
                                cm.srv.last = cm.liveLastReport
                            elseif cm.srv.last ~= nil and (cm.srv.last.roundList == nil or #cm.srv.last.roundList == 0)
                                    and cm.liveRoundSnapshot ~= nil and #cm.liveRoundSnapshot > 0 then
                                cm.srv.last.roundList = cm.liveRoundSnapshot
                            end
                        end
                        if triggerAutoOpen == true and cm.autoOpen == true then
                            cm.pendingAutoOpen = true
                            cm.postBattleWait = 0
                        end
                        if cm.tabletOpen and cm.refreshTablet ~= nil then
                            pcall(cm.refreshTablet)
                        end
                    end

                    local function getBattleRefs()
                        local bi, gm = nil, nil
                        pcall(function()
                            local gpm = CS.RPG.Client.GlobalVars.s_GamePhaseManager
                            local phase = (gpm ~= nil) and gpm:GetCurrentPhase() or nil
                            bi = (phase ~= nil) and phase.BattleInstanceRef or nil
                            gm = (bi ~= nil) and bi.TurnBasedGameModeRef or nil
                        end)
                        return bi, gm
                    end

                    local function applySandboxToEnemy(ent, ac)
                        local cfg, rid = cm.simCfg, ent.RuntimeID
                        if cfg == nil or cfg.active ~= true or cm.st.patched[rid] then return end
                        cm.st.patched[rid] = true
                        pcall(function()
                            local AP, PM, ctx = GC.AbilityProperty, GC.PropertyModifyFunction, getModCtx()
                            if cfg.infiniteHp == true then
                                -- Native Hard HP Lock (cannot die even from 1-shot nuke) + 500M HP pool
                                local fpOne = toFp(1)
                                if fpOne ~= nil then pcall(function() ac:LockHP("__BASSAPS_INF_HP", fpOne, GC.LockHPStrength.Hard) end) end
                                local curMax = fpNum(ac:GetProperty(AP.MaxHP))
                                local addHp = math.max(0, INF_POOL - curMax)
                                if addHp > 0 then
                                    local fpAdd = toFp(math.floor(addHp))
                                    if fpAdd ~= nil then pcall(function() ac:StackProperty(AP.HPDelta, fpAdd) end) end
                                end
                                local newMax = fpNum(ac:GetProperty(AP.MaxHP))
                                if newMax < INF_POOL * 0.5 and ctx ~= nil then
                                    local fpHp = toFp(INF_POOL)
                                    if fpHp ~= nil then pcall(function() ac:ModifyProperty(AP.BaseHP, PM.Set, fpHp, ctx) end) end
                                    newMax = fpNum(ac:GetProperty(AP.MaxHP))
                                end
                                if newMax <= 0 then newMax = INF_POOL end
                                setEnemyCurrentHp(ac, newMax)
                                cm.st.prevHp[rid] = newMax; cm.st.infTaken[rid] = cm.st.infTaken[rid] or 0
                            elseif cfg.hpOverride ~= nil and cfg.hpOverride > 0 then
                                local safeHp = math.min(900000000, cfg.hpOverride)
                                local fpHp, fpZero = toFp(safeHp), toFp(0)
                                if fpHp ~= nil and fpZero ~= nil and ctx ~= nil then
                                    pcall(function()
                                        ac:ModifyProperty(AP.BaseHP, PM.Set, fpHp, ctx)
                                        ac:ModifyProperty(AP.HPAddedRatio, PM.Set, fpZero, ctx)
                                        ac:ModifyProperty(AP.HPDelta, PM.Set, fpZero, ctx)
                                    end)
                                end
                                local newMax = fpNum(ac:GetProperty(AP.MaxHP))
                                if newMax <= 0 then newMax = safeHp end
                                setEnemyCurrentHp(ac, newMax); cm.st.prevHp[rid] = newMax
                            elseif cfg.hpMul ~= nil and math.abs(cfg.hpMul - 1.0) > 0.001 then
                                local curMax = fpNum(ac:GetProperty(AP.MaxHP))
                                if curMax > 0 then
                                    local targetMax = math.min(900000000, math.max(1, math.floor(curMax * cfg.hpMul)))
                                    local delta = targetMax - curMax
                                    if delta > 0 then
                                        local fpAdd = toFp(math.floor(delta))
                                        if fpAdd ~= nil then pcall(function() ac:StackProperty(AP.HPDelta, fpAdd) end) end
                                    elseif ctx ~= nil then
                                        local fpHp, fpZero = toFp(targetMax), toFp(0)
                                        if fpHp ~= nil and fpZero ~= nil then
                                            pcall(function()
                                                ac:ModifyProperty(AP.BaseHP, PM.Set, fpHp, ctx)
                                                ac:ModifyProperty(AP.HPAddedRatio, PM.Set, fpZero, ctx)
                                                ac:ModifyProperty(AP.HPDelta, PM.Set, fpZero, ctx)
                                            end)
                                        end
                                    end
                                    local newMax = fpNum(ac:GetProperty(AP.MaxHP))
                                    if newMax <= 0 then newMax = targetMax end
                                    setEnemyCurrentHp(ac, newMax); cm.st.prevHp[rid] = newMax
                                end
                            end
                            if cfg.atkMul ~= nil and math.abs(cfg.atkMul - 1.0) > 0.001 and ctx ~= nil then
                                local fpAtk, fpZero = toFp(math.max(0, math.floor(fpNum(ac:GetProperty(AP.BaseAttack)) * cfg.atkMul))), toFp(0)
                                if fpAtk ~= nil then
                                    pcall(function()
                                        ac:ModifyProperty(AP.BaseAttack, PM.Set, fpAtk, ctx)
                                        if cfg.atkMul <= 0.001 and fpZero ~= nil then
                                            ac:ModifyProperty(AP.AttackAddedRatio, PM.Set, fpZero, ctx)
                                            ac:ModifyProperty(AP.AttackDelta, PM.Set, fpZero, ctx)
                                        end
                                    end)
                                end
                            end
                            if cfg.defOverride ~= nil and cfg.defOverride >= 0 and ctx ~= nil then
                                local fpDef = toFp(cfg.defOverride)
                                if fpDef ~= nil then pcall(function() ac:ModifyProperty(AP.DefenceOverride, PM.Set, fpDef, ctx) end) end
                            end
                            if cfg.spdOverride ~= nil and cfg.spdOverride > 0 and ctx ~= nil then
                                local fpSpd = toFp(cfg.spdOverride)
                                if fpSpd ~= nil then
                                    pcall(function()
                                        ac:ModifyProperty(AP.SpeedOverride, PM.Set, fpSpd, ctx)
                                        ac:RefreshSpeed(ctx)
                                    end)
                                end
                            end
                            if cfg.toughOverride ~= nil and cfg.toughOverride > 0 then
                                local fpT = toFp(cfg.toughOverride)
                                if fpT ~= nil then pcall(function() ac:InitStance(1, fpT, fpT) end) end
                            end
                            if cfg.weakMask ~= nil and cfg.weakMask >= 0 and ac.Weakness ~= nil then
                                pcall(function()
                                    local WOP = GC.WeaknessStackOperationType
                                    ac.Weakness:ResetWeakness(WOP.Override, GC.AttackDamageType.AllType)
                                    if cfg.weakMask > 0 then
                                        ac.Weakness:StackWeakness(ent, WOP.Override, cfg.weakMask)
                                    end
                                end)
                            end
                            if cfg.res ~= nil then
                                local elemMap = {
                                    physical = {GC.AttackDamageType.Physical, AP.PhysicalResistance},
                                    fire = {GC.AttackDamageType.Fire, AP.FireResistance},
                                    ice = {GC.AttackDamageType.Ice, AP.IceResistance},
                                    thunder = {GC.AttackDamageType.Thunder, AP.ThunderResistance},
                                    wind = {GC.AttackDamageType.Wind, AP.WindResistance},
                                    quantum = {GC.AttackDamageType.Quantum, AP.QuantumResistance},
                                    imaginary = {GC.AttackDamageType.Imaginary, AP.ImaginaryResistance}
                                }
                                local allVal = cfg.res["all"]
                                for k, pair in pairs(elemMap) do
                                    local rv = cfg.res[k]
                                    if rv == nil then rv = allVal end
                                    if rv ~= nil then
                                        local fpR = toFp(rv)
                                        if fpR ~= nil then
                                            pcall(function()
                                                ac:InitElementResistance(pair[1], fpR)
                                                ac:RefreshResistance(pair[2])
                                            end)
                                        end
                                    end
                                end
                            end
                        end)
                    end

                    local function getEnemyLabel(ent, cd)
                        local cid = 0
                        if cd ~= nil then pcall(function() cid = cd.CharacterID end) end
                        local nm = nil
                        pcall(function() nm = ent.Name end)
                        if nm ~= nil and nm ~= "" then
                            nm = nm:gsub("^Monster_", ""):gsub("_00$", "")
                            if #nm > 16 then nm = nm:sub(1, 16) end
                            return nm
                        end
                        return cid > 0 and ("ID:" .. tostring(cid)) or ("Enemy" .. tostring(ent.RuntimeID))
                    end

                    local function readModifiersSummary(ac)
                        local list = {}
                        pcall(function()
                            local seen = {}
                            for idx = 0, 15 do
                                local ok, mod = pcall(function() return ac:GetModifierByIndex(idx) end)
                                if not ok or mod == nil then break end
                                local life, layer, mname = 0, 0, nil
                                pcall(function() life = mod.CurrentLife end)
                                pcall(function() layer = mod.Layer end)
                                pcall(function()
                                    local cfg = mod.ConfigRef
                                    if cfg ~= nil and cfg.Name ~= nil then mname = cfg.Name end
                                end)
                                if mname == nil or mname == "" then pcall(function() mname = mod.KeyForStatusConfig end) end
                                if mname ~= nil and mname ~= "" and not mname:find("Passive") and not mname:find("System") and not mname:find("Check") then
                                    local short = mname:gsub("^M[A-Za-z0-9]+_", ""):gsub("^Status_", ""):gsub("^Modifier_", "")
                                    if #short > 12 then short = short:sub(1, 12) end
                                    if not seen[short] then
                                        seen[short] = true
                                        local tag = short
                                        if layer > 1 then tag = tag .. "x" .. tostring(layer) end
                                        if life > 0 and life < 90 then tag = tag .. "(" .. tostring(life) .. "T)" end
                                        list[#list + 1] = tag
                                        if #list >= 3 then break end
                                    end
                                end
                            end
                        end)
                        return #list > 0 and table.concat(list, " ") or "-"
                    end

                    local function atkLbl(at)
                        local s = tostring(at or "")
                        if s:find("Normal") then return "通常" end
                        if s:find("BPSkill") then return "スキル" end
                        if s:find("Ultra") then return "必殺技" end
                        if s:find("Insert") or s:find("Pursued") then return "追加攻撃" end
                        if s:find("DOT") then return "持続" end
                        if s:find("ElementDamage") then return "撃破" end
                        if s:find("Servant") then return "精霊" end
                        if s:find("TrueDamage") then return "確定" end
                        return "他"
                    end

                    local function readEngineStats(bi, gm, list)
                        local stat = nil
                        pcall(function()
                            local gw = bi.GameWorldRef
                            local em = (gw ~= nil) and gw.EntityManagerRef or nil
                            if em ~= nil and em.LevelEntity ~= nil then stat = em.LevelEntity:GetComponent(typeof(GC.StatisticsComponent)) end
                        end)
                        if stat == nil then return nil end

                        local res, seen, tCd = { total = 0, avatars = {} }, {}, typeof(GC.CharacterDataComponent)
                        local function readOne(cid, st)
                            if st == nil or seen[cid] then return end
                            seen[cid] = true
                            local skMap, skSum, brkSum, infoDmg = {}, 0, 0, 0
                            pcall(function()
                                if st.FNFFCPLHPGI ~= nil then
                                    local it = st.FNFFCPLHPGI:GetEnumerator()
                                    while it:MoveNext() do
                                        local k, v = atkLbl(it.Current.Key), tonumber(it.Current.Value) or 0
                                        if v > 0 then skMap[k] = (skMap[k] or 0) + v; skSum = skSum + v end
                                    end
                                end
                            end)
                            pcall(function()
                                if st.HNJNDLEFMBE ~= nil then
                                    local it = st.HNJNDLEFMBE:GetEnumerator()
                                    while it:MoveNext() do
                                        local v = tonumber(it.Current.Value) or 0
                                        if v > 0 then brkSum = brkSum + v end
                                    end
                                end
                            end)
                            if brkSum > 0 and (skMap["撃破"] or 0) <= 0 then skMap["撃破"] = brkSum end
                            pcall(function() if st.avatarBattleInfo ~= nil then infoDmg = tonumber(st.avatarBattleInfo.CHHDAKCOACO) or 0 end end)
                            local tot = math.max(infoDmg, skSum)
                            if tot > 0 or cid > 0 then
                                res.avatars[#res.avatars + 1] = { id = cid, dmg = tot, brk = brkSum, skills = skMap }
                                res.total = res.total + tot
                            end
                        end

                        if list ~= nil then
                            for i = 0, (list.Count or 0) - 1 do
                                local ent, team = list[i], nil
                                if ent ~= nil then
                                    pcall(function() team = ent.Team end)
                                    if team == GC.TeamType.TeamLight then
                                        local cid, st = 0, nil
                                        pcall(function() local cd = ent:GetComponent(tCd); if cd ~= nil then cid = cd.CharacterID or 0 end end)
                                        pcall(function() st = stat:GetCharacterStt(ent) end)
                                        if st == nil then pcall(function() st = stat:GetServantStt(ent) end) end
                                        if st == nil and cid > 0 then pcall(function() st = stat:GetAvatarSttByAvatarId(cid) end) end
                                        if st ~= nil then readOne(cid, st) end
                                    end
                                end
                            end
                        end
                        for cid, _ in pairs(cm.avNames or {}) do
                            if not seen[cid] then
                                local st = nil
                                pcall(function() st = stat:GetAvatarSttByAvatarId(cid) end)
                                if st ~= nil then readOne(cid, st) end
                            end
                        end
                        return res
                    end

                    local function snapshotAndUploadLiveBattle()
                        local out, rStrs, sumDmg, maxR = {}, {}, 0, (cm.st.maxRound or 1)
                        for ri = 1, maxR do
                            local d, av = math.floor((cm.st.roundDmg[ri] or 0) + 0.5), (cm.st.roundAv[ri] or 0)
                            sumDmg = sumDmg + d
                            if d > 0 or ri == 1 then
                                out[#out + 1] = { r = ri, dmg = d, av = av }
                                rStrs[#rStrs + 1] = string.format("%d:%d:%.1f", ri, d, av)
                            end
                        end
                        cm.liveRoundSnapshot = out
                        local avObjs, avStrs, avSum = {}, {}, 0
                        for cid, d in pairs(cm.st.avDmg or {}) do
                            local dv = math.floor(d + 0.5)
                            if dv > 0 then
                                avSum = avSum + dv
                                local skArr, skStrs = {}, {}
                                for sk, sv in pairs((cm.st.avSkill or {})[cid] or {}) do
                                    local svv = math.floor(sv + 0.5)
                                    if svv > 0 then
                                        skArr[#skArr + 1] = { k = sk, v = svv, max = 0, cnt = 0 }
                                        skStrs[#skStrs + 1] = sk .. "=" .. tostring(svv)
                                    end
                                end
                                table.sort(skArr, function(a, b) return a.v > b.v end)
                                avObjs[#avObjs + 1] = { id = cid, name = cm.avNames[cid] or ("ID:" .. tostring(cid)), lv = 80, e = 0, dmg = dv, pct = 0, brk = math.floor((cm.st.avBrk[cid] or 0) + 0.5), skills = skArr }
                                avStrs[#avStrs + 1] = string.format("%d:%d:%s", cid, dv, table.concat(skStrs, ";"))
                            end
                        end
                        local tot = math.max(cm.st.engTotal or 0, math.max(sumDmg, avSum))
                        if tot <= 0 then return end
                        table.sort(avObjs, function(a, b) return a.dmg > b.dmg end)
                        for _, a in ipairs(avObjs) do a.pct = tot > 0 and (a.dmg * 100.0 / tot) or 0 end
                        local totAv = cm.st.lastAv or 0
                        cm.liveLastReport = {
                            label = "", endStatus = "END",
                            scenario = (cm.srv ~= nil and cm.srv.simDesc ~= "") and cm.srv.simDesc or "ライブ計測",
                            rounds = maxR, roundsLimit = (cm.simCfg ~= nil and cm.simCfg.roundsLimit) or 0,
                            av = totAv, total = tot, dmgPerR = math.floor(tot / math.max(1, maxR)),
                            dpav = totAv > 0 and math.floor(tot / totAv) or 0,
                            team = {}, avatars = avObjs, roundList = out
                        }
                        if cm.srv ~= nil and (cm.srv.last == nil or (cm.srv.last.total or 0) <= 0) then
                            cm.srv.last = cm.liveLastReport
                        end
                        cm.execCmd(string.format("/dps _live %d|%.1f|%s|%s", maxR, totAv, table.concat(rStrs, ","), table.concat(avStrs, ",")), false, true)
                    end

                    local function combatTick(fc)
                        if keyDown(UE.KeyCode.F11, "f11") then cm.setMonitorEnabled(not cm.monitorEnabled) end
                        if keyDown(UE.KeyCode.F12, "f12") then
                            if cm.setTabletOpen ~= nil then cm.setTabletOpen(not cm.tabletOpen) end
                        end
                        if cm.tabletOpen and keyDown(UE.KeyCode.Escape, "escape") then
                            if cm.setTabletOpen ~= nil then cm.setTabletOpen(false) end
                        end

                        if cm.tabletOpen then
                            pcall(function()
                                if not UE.Cursor.visible then UE.Cursor.visible = true end
                                if UE.Cursor.lockState ~= UE.CursorLockMode.None then UE.Cursor.lockState = UE.CursorLockMode.None end
                            end)
                        end

                        local bi, gm = getBattleRefs()
                        if bi == nil or gm == nil then
                            if cm.wasInBattle then
                                snapshotAndUploadLiveBattle()
                                cm.wasInBattle = false
                                cm.simCfg = nil
                                if cm.autoOpen == true and cm.liveLastReport ~= nil and (cm.liveLastReport.total or 0) > 0 then
                                    cm.pendingAutoOpen = true
                                    cm.postBattleWait = 0
                                end
                            end
                            setMonitorVisible(false)
                            if cm.pendingAutoOpen then
                                cm.postBattleWait = (cm.postBattleWait or 0) + 1
                                if cm.postBattleWait >= 35 then
                                    cm.pendingAutoOpen = false
                                    cm.postBattleWait = 0
                                    if cm.setTabletOpen ~= nil then cm.setTabletOpen(true) end
                                end
                            end
                            return
                        end

                        cm.wasInBattle = true
                        if cm.tabletOpen and cm.setTabletOpen ~= nil then cm.setTabletOpen(false) end

                        local bid = 0
                        pcall(function() bid = bi.BattleID end)
                        if bid ~= 0 and bid ~= cm.battleId then resetBattleState(bid) end
                        cm.st.battleFrames = (cm.st.battleFrames or 0) + 1

                        local list = nil
                        pcall(function() list = gm:GetActionEntityList() end)
                        if list == nil then return end

                        local chalRound, waveAv, roundLimit = 1, 0, 0
                        pcall(function() chalRound = (gm.ChallengeTurnAcc or 0) + 1 end)
                        pcall(function() waveAv = fpNum(gm.ElapsedActionDelay) end)
                        pcall(function() roundLimit = gm.ChallengeTurnLimit or 0 end)
                        if roundLimit <= 0 and cm.simCfg ~= nil and cm.simCfg.active == true and (cm.simCfg.roundsLimit or 0) > 0 then
                            roundLimit = cm.simCfg.roundsLimit
                        end
                        -- Wave-safe cumulative AV (like Veritas relative_AV): if Wave 2 resets ElapsedActionDelay, preserve prior AV
                        if waveAv + 1.0 < (cm.st.prevWaveAv or 0) then
                            cm.st.accumAvBase = (cm.st.accumAvBase or 0) + (cm.st.prevWaveAv or 0)
                        end
                        cm.st.prevWaveAv = waveAv
                        local elapsedAv = (cm.st.accumAvBase or 0) + waveAv

                        -- Exact HSR Memory of Chaos Cycle math: 0R = 0..150 AV, 1R = 150..250 AV, 2R = 250..350 AV (+100 AV per cycle)
                        local avRound, remAv = 1, 150.0 - elapsedAv
                        if elapsedAv >= 150.0 then
                            avRound = 2 + math.floor((elapsedAv - 150.0) / 100.0)
                            remAv = 100.0 - ((elapsedAv - 150.0) % 100.0)
                        end
                        if remAv < 0 then remAv = 0 end
                        local curRound = math.max(chalRound, avRound)
                        if curRound > (cm.st.maxRound or 1) then cm.st.maxRound = curRound end
                        cm.st.roundAv[curRound] = elapsedAv
                        cm.st.lastAv = elapsedAv

                        -- Engine-native live StatisticsComponent read (exact total damage, per-character, per-AttackType — works even on Infinite HP!)
                        if (fc % 6) == 0 then
                            local eng = readEngineStats(bi, gm, list)
                            if eng ~= nil and eng.total > 0 then
                                local diff = eng.total - (cm.st.prevEngTotal or 0)
                                if diff > 0.5 then
                                    cm.st.roundDmg[curRound] = (cm.st.roundDmg[curRound] or 0) + diff
                                    cm.st.prevEngTotal = eng.total
                                end
                                cm.st.engTotal = eng.total
                                for _, a in ipairs(eng.avatars) do
                                    cm.st.avDmg[a.id] = a.dmg
                                    cm.st.avBrk[a.id] = a.brk
                                    cm.st.avSkill[a.id] = a.skills
                                end
                            end
                        end

                        local tAc, tCd, AP, isInf, enemies = typeof(GC.TurnBasedAbilityComponent), typeof(GC.CharacterDataComponent), GC.AbilityProperty, (cm.simCfg ~= nil and cm.simCfg.active == true and cm.simCfg.infiniteHp == true), {}

                        local cnt = list.Count or 0
                        for i = 0, cnt - 1 do
                            local ent = list[i]
                            if ent ~= nil then
                                local team = nil
                                pcall(function() team = ent.Team end)
                                if team == GC.TeamType.TeamDark then
                                    local ac, cd = nil, nil
                                    pcall(function() ac = ent:GetComponent(tAc) end)
                                    pcall(function() cd = ent:GetComponent(tCd) end)
                                    if ac ~= nil then
                                        if cm.st.battleFrames >= 3 then
                                            applySandboxToEnemy(ent, ac)
                                        end
                                        local curHp = fpNum(ac:GetProperty(AP.CurrentHP))
                                        local maxHp = fpNum(ac:GetProperty(AP.MaxHP))
                                        local rid = ent.RuntimeID
                                        local prev = cm.st.prevHp[rid]
                                        if prev ~= nil and prev > curHp + 0.5 then
                                            local delta = prev - curHp
                                            cm.st.infTaken[rid] = (cm.st.infTaken[rid] or 0) + delta
                                            -- Fallback HP-delta tracking only if StatisticsComponent hasn't reported damage yet
                                            if (cm.st.engTotal or 0) <= 0 then
                                                cm.st.roundDmg[curRound] = (cm.st.roundDmg[curRound] or 0) + delta
                                                local atkEnt, atkId, skTag = nil, 0, "他"
                                                pcall(function() atkEnt = ac.DamageAttacker end)
                                                if atkEnt == nil then pcall(function() atkEnt = gm.CurrentTurnOwnerEntity end) end
                                                if atkEnt ~= nil then
                                                    pcall(function() local aCd = atkEnt:GetComponent(tCd); if aCd ~= nil then atkId = aCd.CharacterID or 0 end end)
                                                    pcall(function() local aAc = atkEnt:GetComponent(tAc); if aAc ~= nil then skTag = atkLbl(aAc.CurrentAttackType) end end)
                                                end
                                                cm.st.avDmg[atkId] = (cm.st.avDmg[atkId] or 0) + delta
                                                if cm.st.avSkill[atkId] == nil then cm.st.avSkill[atkId] = {} end
                                                cm.st.avSkill[atkId][skTag] = (cm.st.avSkill[atkId][skTag] or 0) + delta
                                            end
                                        end
                                        -- Infinite HP maintenance: keep native Hard LockHP active + auto-refill CurrentHP to MaxHP
                                        if isInf and cm.st.patched[rid] then
                                            local locked = false
                                            pcall(function() locked = ac:IsHPLockByKey("__BASSAPS_INF_HP") end)
                                            if not locked then
                                                local fpOne = toFp(1)
                                                if fpOne ~= nil then pcall(function() ac:LockHP("__BASSAPS_INF_HP", fpOne, GC.LockHPStrength.Hard) end) end
                                            end
                                            if maxHp > 0 and curHp < (maxHp * 0.75) then
                                                if setEnemyCurrentHp(ac, maxHp) then
                                                    curHp = maxHp
                                                end
                                            end
                                        end
                                        cm.st.prevHp[rid] = curHp
                                        if curHp > 0 then
                                            enemies[#enemies + 1] = {ent = ent, ac = ac, cd = cd, rid = rid, hp = curHp, maxHp = maxHp}
                                        end
                                    end
                                end
                            end
                        end

                        if not cm.monitorEnabled then setMonitorVisible(false); return end
                        if (fc - (cm.st.lastUiTick or 0)) < 8 then return end
                        cm.st.lastUiTick = fc
                        if not ensureMonitorUi() then return end
                        setMonitorVisible(true)

                        local elines, tag = {}, (isInf and " <color=#38BDF8>[無限HP]</color>" or ((cm.simCfg ~= nil and cm.simCfg.active) and " <color=#FDE047>[SIM]</color>" or ""))
                        elines[#elines + 1] = string.format("<color=#FB7185><b>[敵実数値モニター]</b></color> %dR | AV %.1f%s", curRound - 1, elapsedAv, tag)
                        for idx, e in ipairs(enemies) do
                            if idx > 5 then break end
                            local ename, stCur, stMax, spd, av = getEnemyLabel(e.ent, e.cd), fpNum(e.ac:GetProperty(AP.CurrentStance)), fpNum(e.ac:GetProperty(AP.MaxStance)), fpNum(e.ac:GetProperty(AP.Speed)), 0
                            if stCur <= 0 then pcall(function() stCur = fpNum(e.ac.SumLeftStanceValue) end) end
                            pcall(function() if spd > 0 then av = fpNum(e.ac.ActionDelayDistance) / spd end end)
                            local buffs = readModifiersSummary(e.ac)
                            if isInf then
                                local takenShow = math.max(cm.st.infTaken[e.rid] or 0, (#enemies == 1) and (cm.st.engTotal or 0) or 0)
                                elines[#elines + 1] = string.format("<color=#FCA5A5><b>[%d] %s</b></color> <color=#38BDF8><b>HP: ∞</b></color> (被ダメ:<color=#FDE047>%s</color>)",
                                    idx, ename, fmtNum(takenShow))
                            else
                                local pct = e.maxHp > 0 and (e.hp * 100.0 / e.maxHp) or 0
                                elines[#elines + 1] = string.format("<color=#FCA5A5><b>[%d] %s</b></color> <color=#FDE047>%s</color>/%s (%.1f%%)",
                                    idx, ename, fmtNum(e.hp), fmtNum(e.maxHp), pct)
                            end
                            elines[#elines + 1] = string.format("  靭性:%s/%s | SPD:%.1f | AV:%.1f", fmtNum(stCur), fmtNum(stMax), spd, av)
                            if buffs ~= "-" then
                                elines[#elines + 1] = string.format("  <size=12><color=#CBD5E1>効果: %s</color></size>", buffs)
                            end
                        end
                        elines[#elines + 1] = isInf
                            and "<size=11><color=#94A3B8>撤退するとタブレットに全ダメージ結果が表示されます | F11:非表示</color></size>"
                            or "<size=11><color=#64748B>F11:敵モニター切替 | 戦闘後F12:解析タブレット</color></size>"
                        pcall(function()
                            cm.ui.monTxt.text = table.concat(elines, "\\n")
                            local h = math.min(440, math.max(92, (#elines * 20) + 22))
                            cm.ui.monRt.sizeDelta = UE.Vector2(360, h)
                        end)

                        -- Render Top-Center Round / Cycle Banner (0R = 0..150 AV, 1R = 150..250 AV, ...)
                        if isAlive(cm.ui.roundTxt) then
                            local sumDmg, reached, line1, rParts = (cm.st.engTotal or 0), (roundLimit > 0 and curRound > roundLimit), "", {}
                            if sumDmg <= 0 then
                                for ri = 1, (cm.st.maxRound or 1) do sumDmg = sumDmg + (cm.st.roundDmg[ri] or 0) end
                            end
                            local cycleZero = curRound - 1
                            if reached then
                                line1 = string.format("<color=#FDE047><b>★ 設定ラウンド到達 (%dR完了 / 累計AV %.1f) — 撤退でタブレット集計！</b></color>", roundLimit, elapsedAv)
                            elseif roundLimit > 0 then
                                line1 = string.format("<color=#38BDF8><b>◆ %dR目</b></color> <color=#FDE047><b>(残り %dR / 制限%dR)</b></color>  |  現R残り <b>%.1f AV</b>  |  累計AV <b>%.1f</b>",
                                    cycleZero, math.max(0, roundLimit - cycleZero), roundLimit, remAv, elapsedAv)
                            else
                                line1 = string.format("<color=#38BDF8><b>◆ %dR目</b></color>  |  現R残り <b>%.1f AV</b>  |  累計AV <b>%.1f</b>",
                                    cycleZero, remAv, elapsedAv)
                            end
                            for ri = math.max(1, curRound - 3), curRound do
                                rParts[#rParts + 1] = string.format("%dR:%s", ri - 1, fmtNum(cm.st.roundDmg[ri] or 0))
                            end
                            local dpavLive = elapsedAv > 0.5 and fmtNum(sumDmg / elapsedAv) or "-"
                            pcall(function()
                                cm.ui.roundTxt.text = line1 .. "\\n" .. string.format("<size=13>累計ダメ: <color=#FDE047><b>%s</b></color> (DPAV %s)  |  <color=#86EFAC>%s</color></size>", fmtNum(sumDmg), dpavLive, table.concat(rParts, "  "))
                                if isAlive(cm.ui.roundLine) then
                                    cm.ui.roundLine.color = reached and UE.Color(0.98, 0.80, 0.28, 1.0) or UE.Color(0.22, 0.74, 0.97, 0.95)
                                end
                            end)
                        end
                    end

                    _G.__BASSAPS_COMBAT_TICK = combatTick
                end)
                """;
    }

    /** Part 2: Interactive 5-Tab Combat Tablet Shell + Tabs 1–3 (Overview / Skill & Rounds / 5-Slot Save & Compare). */
    public static String buildCombatTabletUiLua() {
        return """
                pcall(function()
                    local UE = CS.UnityEngine
                    local UI = CS.UnityEngine.UI
                    local cm = rawget(_G, "__BASSAPS_COMBAT")
                    if cm == nil then return end

                    cm.tabIdx = cm.tabIdx or 1
                    cm.selCharIdx = cm.selCharIdx or 0
                    cm.selSlotKey = cm.selSlotKey or 0
                    cm.cmpA = cm.cmpA or 0
                    cm.cmpB = cm.cmpB or 1

                    local isAlive = cm._isAlive or function(o) return o ~= nil end
                    local fmtNum = cm._fmtNum or function(n) return tostring(math.floor((n or 0) + 0.5)) end
                    local getFont = cm._getFont

                    local C = {
                        BG     = UE.Color(0.04, 0.06, 0.11, 0.96),
                        CARD   = UE.Color(0.08, 0.11, 0.19, 0.96),
                        CARD2  = UE.Color(0.11, 0.16, 0.27, 0.98),
                        ACCENT = UE.Color(0.22, 0.74, 0.97, 1.0),
                        GOLD   = UE.Color(0.98, 0.80, 0.28, 1.0),
                        GREEN  = UE.Color(0.24, 0.84, 0.58, 1.0),
                        RED    = UE.Color(0.95, 0.36, 0.42, 1.0),
                        MUTED  = UE.Color(0.58, 0.65, 0.76, 1.0),
                        WHITE  = UE.Color(0.96, 0.98, 1.0, 1.0),
                        DARK   = UE.Color(0.03, 0.06, 0.12, 1.0)
                    }
                    local BAR_COLORS = {
                        UE.Color(0.96, 0.45, 0.71, 0.95),
                        UE.Color(0.22, 0.74, 0.97, 0.95),
                        UE.Color(0.65, 0.54, 0.98, 0.95),
                        UE.Color(0.24, 0.84, 0.58, 0.95),
                        UE.Color(0.98, 0.75, 0.26, 0.95)
                    }
                    cm._C = C

                    local function mkBox(parent, name, x, y, w, h, col)
                        local go = UE.GameObject(name)
                        go.transform:SetParent(parent.transform, false)
                        local rt = go:AddComponent(typeof(UE.RectTransform))
                        rt.anchorMin = UE.Vector2(0, 1)
                        rt.anchorMax = UE.Vector2(0, 1)
                        rt.pivot = UE.Vector2(0, 1)
                        rt.anchoredPosition = UE.Vector2(x, -y)
                        rt.sizeDelta = UE.Vector2(w, h)
                        local img = go:AddComponent(typeof(UI.Image))
                        img.color = col
                        img.raycastTarget = false
                        return go, rt, img
                    end

                    local function mkText(parent, name, x, y, w, h, str, size, align, col)
                        local go = UE.GameObject(name)
                        go.transform:SetParent(parent.transform, false)
                        local rt = go:AddComponent(typeof(UE.RectTransform))
                        rt.anchorMin = UE.Vector2(0, 1)
                        rt.anchorMax = UE.Vector2(0, 1)
                        rt.pivot = UE.Vector2(0, 1)
                        rt.anchoredPosition = UE.Vector2(x, -y)
                        rt.sizeDelta = UE.Vector2(w, h)
                        local txt = go:AddComponent(typeof(UI.Text))
                        if getFont ~= nil then txt.font = getFont() end
                        txt.text = str or ""
                        txt.fontSize = size or 16
                        txt.supportRichText = true
                        txt.alignment = align or UE.TextAnchor.MiddleLeft
                        txt.horizontalOverflow = UE.HorizontalWrapMode.Wrap
                        txt.verticalOverflow = UE.VerticalWrapMode.Overflow
                        txt.color = col or C.WHITE
                        txt.raycastTarget = false
                        return go, txt
                    end

                    local function mkBtn(parent, name, x, y, w, h, label, size, bgCol, txtCol, onClick)
                        local go, rt, img = mkBox(parent, name, x, y, w, h, bgCol)
                        img.raycastTarget = true
                        local btn = go:AddComponent(typeof(UI.Button))
                        btn.targetGraphic = img
                        local _, txt = mkText(go, "Lbl", 0, 0, w, h, label, size or 14, UE.TextAnchor.MiddleCenter, txtCol or C.WHITE)
                        btn.onClick:AddListener(function() pcall(onClick) end)
                        return go, btn, img, txt
                    end
                    cm._mkBox = mkBox; cm._mkText = mkText; cm._mkBtn = mkBtn

                    local function clearChildren(parent)
                        if not isAlive(parent) then return end
                        pcall(function()
                            local tr = parent.transform
                            for i = tr.childCount - 1, 0, -1 do
                                UE.Object.Destroy(tr:GetChild(i).gameObject)
                            end
                        end)
                    end

                    local function getReportByKey(k)
                        if cm.srv == nil then return nil end
                        if k == 0 then return cm.srv.last end
                        return cm.srv.slots ~= nil and cm.srv.slots[k] or nil
                    end

                    local function getReportTitle(k, r)
                        if k == 0 then return "今回の戦闘" end
                        if r ~= nil and r.label ~= nil and r.label ~= "" then return "#" .. tostring(k) .. " " .. r.label end
                        return "スロット #" .. tostring(k)
                    end

                    local function renderTab1(root)
                        local r = cm.srv ~= nil and cm.srv.last or nil
                        if r == nil then
                            mkBox(root, "Empty", 0, 12, 1088, 130, C.CARD)
                            mkText(root, "EmptyT", 24, 30, 1040, 90,
                                "<color=#38BDF8><b>まだ戦闘データがありません</b></color>\\n戦闘を1回終える（または無限HP戦で撤退する）と自動で解析結果が表示されます。\\n上のタブ <color=#FDE047>「4. 検証エネミー作成」</color> からボタンだけで敵を召喚できます！",
                                17, UE.TextAnchor.MiddleLeft, C.WHITE)
                            return
                        end

                        mkBox(root, "ScenBox", 0, 0, 1088, 44, C.CARD)
                        local teamStr = ""
                        if r.team ~= nil and #r.team > 0 then
                            local tp = {}
                            for _, m in ipairs(r.team) do
                                tp[#tp + 1] = string.format("%s(Lv%d E%d)", m.name, m.lv or 80, m.e or 0)
                            end
                            teamStr = "  <color=#94A3B8>|</color>  <color=#BAE6FD>" .. table.concat(tp, " / ") .. "</color>"
                        end
                        mkText(root, "ScenTxt", 16, 4, 1056, 36,
                            "<color=#FDE047><b>[" .. tostring(r.endStatus or "WIN") .. "]</b></color> " .. tostring(r.scenario or "") .. teamStr,
                            14, UE.TextAnchor.MiddleLeft, C.WHITE)

                        local rLimitStr = (r.roundsLimit or 0) > 0 and (" / " .. tostring(r.roundsLimit) .. "R") or ""
                        local kpis = {
                            { "総ダメージ", fmtNum(r.total or 0), C.GOLD },
                            { "経過ラウンド", tostring(r.rounds or 1) .. "R" .. rLimitStr, C.ACCENT },
                            { "消費行動値 (AV)", string.format("%.1f AV", r.av or 0), C.GREEN },
                            { "ラウンド平均 / DPAV", fmtNum(r.dmgPerR or 0) .. "/R  (" .. fmtNum(r.dpav or 0) .. "/AV)", UE.Color(0.75, 0.65, 1.0, 1.0) }
                        }
                        for i, k in ipairs(kpis) do
                            local kx = (i - 1) * 276
                            local kw = (i == 4) and 260 or 262
                            mkBox(root, "Kpi" .. i, kx, 54, kw, 80, C.CARD)
                            mkBox(root, "KpiBar" .. i, kx, 54, kw, 3, k[3])
                            mkText(root, "KpiLbl" .. i, kx + 14, 60, kw - 28, 22, k[1], 13, UE.TextAnchor.MiddleLeft, C.MUTED)
                            mkText(root, "KpiVal" .. i, kx + 14, 86, kw - 28, 40, "<b>" .. k[2] .. "</b>", i == 4 and 18 or 24, UE.TextAnchor.MiddleLeft, k[3])
                        end

                        mkText(root, "SecHdr", 4, 146, 600, 26, "<color=#38BDF8><b>◆ キャラ別ダメージ比率・貢献度</b></color>", 15, UE.TextAnchor.MiddleLeft, C.WHITE)
                        local rowY = 178
                        for idx, a in ipairs(r.avatars or {}) do
                            if idx > 5 then break end
                            local col = BAR_COLORS[((idx - 1) % #BAR_COLORS) + 1]
                            mkBox(root, "AvCard" .. idx, 0, rowY, 1088, 60, C.CARD)
                            mkBox(root, "AvStrip" .. idx, 0, rowY, 5, 60, col)
                            mkText(root, "AvNm" .. idx, 18, rowY + 5, 250, 25,
                                string.format("<b>%d. %s</b> <size=13><color=#94A3B8>Lv%d E%d</color></size>", idx, a.name or "?", a.lv or 80, a.e or 0),
                                16, UE.TextAnchor.MiddleLeft, C.WHITE)
                            local skPts = {}
                            for si = 1, math.min(3, #(a.skills or {})) do
                                local sk = a.skills[si]
                                local spct = (a.dmg or 0) > 0 and (sk.v * 100.0 / a.dmg) or 0
                                skPts[#skPts + 1] = string.format("%s %.0f%%", sk.k, spct)
                            end
                            local brkStr = (a.brk or 0) > 0 and (" | 撃破:" .. fmtNum(a.brk)) or ""
                            mkText(root, "AvSub" .. idx, 18, rowY + 32, 480, 22,
                                "<color=#94A3B8>" .. (#skPts > 0 and table.concat(skPts, " / ") or "スキル内訳なし") .. brkStr .. "</color>",
                                13, UE.TextAnchor.MiddleLeft, C.MUTED)
                            mkBox(root, "BarBg" .. idx, 514, rowY + 21, 350, 18, UE.Color(0.03, 0.05, 0.09, 1.0))
                            local pct = math.max(0, math.min(100, a.pct or 0))
                            mkBox(root, "BarFill" .. idx, 514, rowY + 21, math.max(4, math.floor(350 * (pct / 100.0))), 18, col)
                            mkText(root, "AvDmg" .. idx, 878, rowY + 5, 196, 26, "<b>" .. fmtNum(a.dmg or 0) .. "</b>", 18, UE.TextAnchor.MiddleRight, C.GOLD)
                            mkText(root, "AvPct" .. idx, 878, rowY + 32, 196, 22, string.format("%.1f%%", pct), 14, UE.TextAnchor.MiddleRight, col)
                            rowY = rowY + 66
                        end
                    end

                    local function renderTab2(root)
                        local r = cm.srv ~= nil and cm.srv.last or nil
                        if r == nil then
                            mkText(root, "Empty2", 20, 30, 800, 40, "まだ戦闘データがありません。", 18, UE.TextAnchor.MiddleLeft, C.MUTED)
                            return
                        end

                        mkBox(root, "LeftPanel", 0, 0, 566, 512, C.CARD)
                        mkText(root, "LHdr", 16, 10, 520, 26, "<color=#38BDF8><b>◆ キャラ別・スキル種別ダメージ内訳</b></color>", 15, UE.TextAnchor.MiddleLeft, C.WHITE)
                        local avs = r.avatars or {}
                        local px = 14
                        local isAll = (cm.selCharIdx == 0)
                        mkBtn(root, "CharAll", px, 44, 72, 30, "全員", 13, isAll and C.ACCENT or C.CARD2, isAll and C.DARK or C.WHITE,
                            function() cm.selCharIdx = 0; cm.refreshTablet() end)
                        px = px + 78
                        for idx, a in ipairs(avs) do
                            if idx > 4 then break end
                            local active = (cm.selCharIdx == idx)
                            local lbl = a.name or ("#" .. idx)
                            if #lbl > 12 then lbl = lbl:sub(1, 12) end
                            mkBtn(root, "Char" .. idx, px, 44, 110, 30, lbl, 13, active and BAR_COLORS[idx] or C.CARD2, active and C.DARK or C.WHITE,
                                function() cm.selCharIdx = idx; cm.refreshTablet() end)
                            px = px + 116
                        end

                        local skMap, totalScopeDmg = {}, 0
                        for idx, a in ipairs(avs) do
                            if cm.selCharIdx == 0 or cm.selCharIdx == idx then
                                totalScopeDmg = totalScopeDmg + (a.dmg or 0)
                                for _, sk in ipairs(a.skills or {}) do
                                    local cur = skMap[sk.k]
                                    if cur == nil then cur = { k = sk.k, v = 0, max = 0, cnt = 0 }; skMap[sk.k] = cur end
                                    cur.v = cur.v + (sk.v or 0)
                                    if (sk.max or 0) > cur.max then cur.max = sk.max end
                                    cur.cnt = cur.cnt + (sk.cnt or 0)
                                end
                            end
                        end
                        local skList = {}
                        for _, v in pairs(skMap) do skList[#skList + 1] = v end
                        table.sort(skList, function(a, b) return a.v > b.v end)

                        local sy = 88
                        if #skList == 0 then
                            mkText(root, "NoSk", 20, 110, 500, 40, "スキル種別データがまだありません。", 15, UE.TextAnchor.MiddleLeft, C.MUTED)
                        else
                            for i, sk in ipairs(skList) do
                                if i > 7 then break end
                                local pct = totalScopeDmg > 0 and (sk.v * 100.0 / totalScopeDmg) or 0
                                local col = BAR_COLORS[((i - 1) % #BAR_COLORS) + 1]
                                mkText(root, "SkNm" .. i, 16, sy, 180, 22, "<b>" .. sk.k .. "</b>", 15, UE.TextAnchor.MiddleLeft, C.WHITE)
                                local meta = string.format("%s (%.1f%%)", fmtNum(sk.v), pct)
                                if sk.max > 0 then meta = meta .. " 最大:" .. fmtNum(sk.max) end
                                if sk.cnt > 0 then meta = meta .. " ×" .. tostring(sk.cnt) end
                                mkText(root, "SkVal" .. i, 180, sy, 370, 22, meta, 13, UE.TextAnchor.MiddleRight, C.GOLD)
                                mkBox(root, "SkBg" .. i, 16, sy + 24, 534, 14, UE.Color(0.03, 0.05, 0.09, 1.0))
                                mkBox(root, "SkFl" .. i, 16, sy + 24, math.max(4, math.floor(534 * math.min(1, pct / 100.0))), 14, col)
                                sy = sy + 55
                            end
                        end

                        mkBox(root, "RightPanel", 580, 0, 508, 512, C.CARD)
                        mkText(root, "RHdr", 596, 10, 470, 26, "<color=#34D399><b>◆ ラウンド別ダメージ推移</b></color>", 15, UE.TextAnchor.MiddleLeft, C.WHITE)
                        mkText(root, "RSub", 596, 36, 470, 22,
                            string.format("経過 %dR | 平均 %s/R | 消費AV %.1f | DPAV %s",
                                r.rounds or 1, fmtNum(r.dmgPerR or 0), r.av or 0, fmtNum(r.dpav or 0)),
                            13, UE.TextAnchor.MiddleLeft, C.MUTED)
                        local rList = r.roundList or {}
                        if #rList == 0 then
                            mkText(root, "NoRnd", 596, 80, 460, 60,
                                "ラウンド別ライブ計測データなし（総ダメ " .. fmtNum(r.total or 0) .. " / " .. tostring(r.rounds or 1) .. "R）",
                                14, UE.TextAnchor.UpperLeft, C.MUTED)
                        else
                            local maxRd, sumRd = 1, 0
                            for _, rd in ipairs(rList) do
                                if (rd.dmg or 0) > maxRd then maxRd = rd.dmg end
                                sumRd = sumRd + (rd.dmg or 0)
                            end
                            local ry = 70
                            for i, rd in ipairs(rList) do
                                if i > 9 then break end
                                local pct = sumRd > 0 and ((rd.dmg or 0) * 100.0 / sumRd) or 0
                                mkText(root, "RLbl" .. i, 596, ry, 60, 24, "<b>R" .. tostring(rd.r) .. "</b>", 15, UE.TextAnchor.MiddleLeft, C.ACCENT)
                                mkBox(root, "RBg" .. i, 654, ry + 5, 242, 14, UE.Color(0.03, 0.05, 0.09, 1.0))
                                mkBox(root, "RFl" .. i, 654, ry + 5, math.max(3, math.floor(242 * ((rd.dmg or 0) / maxRd))), 14, C.GREEN)
                                mkText(root, "RVal" .. i, 902, ry, 170, 24,
                                    string.format("%s <color=#94A3B8>(%.0f%%)</color>", fmtNum(rd.dmg or 0), pct),
                                    13, UE.TextAnchor.MiddleRight, C.WHITE)
                                ry = ry + 43
                            end
                        end
                    end

                    local function renderTab3(root)
                        mkText(root, "SListHdr", 4, 0, 450, 24, "<color=#38BDF8><b>◆ サーバーDB保存スロット（最大5編成・ワンクリック保存）</b></color>", 14, UE.TextAnchor.MiddleLeft, C.WHITE)
                        local sy = 30
                        for _, k in ipairs({ 0, 1, 2, 3, 4, 5 }) do
                            local rep = getReportByKey(k)
                            local isSel = (cm.selSlotKey == k)
                            local go, _, img = mkBox(root, "SlotCard" .. k, 0, sy, 468, 72, isSel and UE.Color(0.12, 0.22, 0.36, 0.98) or C.CARD)
                            img.raycastTarget = true
                            local btn = go:AddComponent(typeof(UI.Button))
                            btn.targetGraphic = img
                            btn.onClick:AddListener(function() cm.selSlotKey = k; cm.refreshTablet() end)
                            if isSel then mkBox(root, "SlotSel" .. k, 0, sy, 4, 72, C.ACCENT) end

                            mkText(root, "STtl" .. k, 12, sy + 6, 260, 24, "<b>" .. getReportTitle(k, rep) .. "</b>", 14, UE.TextAnchor.MiddleLeft, rep ~= nil and C.WHITE or C.MUTED)
                            if rep ~= nil then
                                mkText(root, "SMeta" .. k, 12, sy + 34, 270, 30,
                                    string.format("総ダメ <color=#FDE047>%s</color> | %dR | %s/R", fmtNum(rep.total or 0), rep.rounds or 1, fmtNum(rep.dmgPerR or 0)),
                                    12, UE.TextAnchor.MiddleLeft, C.MUTED)
                            else
                                mkText(root, "SMeta" .. k, 12, sy + 34, 270, 30, k == 0 and "（まだ戦闘データなし）" or "（空きスロット）", 12, UE.TextAnchor.MiddleLeft, C.MUTED)
                            end

                            -- 1-click Save / Del for slots 1..5
                            if k >= 1 then
                                mkBtn(root, "Save" .. k, 286, sy + 18, 52, 34, "保存", 13, UE.Color(0.12, 0.42, 0.32, 0.95), C.WHITE,
                                    function() cm.execCmd("/dps save " .. k, false) end)
                                mkBtn(root, "Del" .. k, 342, sy + 18, 42, 34, "消", 13, UE.Color(0.45, 0.16, 0.20, 0.9), C.WHITE,
                                    function() cm.execCmd("/dps del " .. k, false) end)
                            end
                            local isA, isB = (cm.cmpA == k), (cm.cmpB == k)
                            mkBtn(root, "BtnA" .. k, 390, sy + 18, 34, 34, "A", 13, isA and C.ACCENT or C.CARD2, isA and C.DARK or C.WHITE,
                                function() cm.cmpA = k; cm.refreshTablet() end)
                            mkBtn(root, "BtnB" .. k, 428, sy + 18, 34, 34, "B", 13, isB and C.GOLD or C.CARD2, isB and C.DARK or C.WHITE,
                                function() cm.cmpB = k; cm.refreshTablet() end)
                            sy = sy + 78
                        end

                        -- Right top: Selected Slot Detail
                        mkBox(root, "DetBox", 482, 0, 606, 282, C.CARD)
                        local selRep = getReportByKey(cm.selSlotKey)
                        mkText(root, "DetHdr", 498, 10, 576, 26,
                            "<color=#FDE047><b>◆ 選択中: " .. getReportTitle(cm.selSlotKey, selRep) .. "</b></color>", 15, UE.TextAnchor.MiddleLeft, C.WHITE)
                        if selRep == nil then
                            mkText(root, "DetEmpty", 498, 52, 560, 60,
                                "このスロットは空です。\\n左の <color=#34D399><b>[保存]</b></color> ボタンを押すと今回の戦闘結果がサーバーへ保存されます。",
                                14, UE.TextAnchor.UpperLeft, C.MUTED)
                        else
                            local tParts = {}
                            for _, m in ipairs(selRep.team or {}) do tParts[#tParts + 1] = string.format("%s(E%d)", m.name, m.e or 0) end
                            mkText(root, "DetInfo", 498, 38, 576, 48,
                                string.format("編成: <color=#BAE6FD>%s</color>\\n条件: %s", #tParts > 0 and table.concat(tParts, " / ") or "-", tostring(selRep.scenario or "-")),
                                13, UE.TextAnchor.UpperLeft, C.WHITE)
                            mkText(root, "DetKpi", 498, 90, 576, 24,
                                string.format("総ダメ: <color=#FDE047><b>%s</b></color> | %dR | AV %.1f | R平均: %s/R | DPAV: %s",
                                    fmtNum(selRep.total or 0), selRep.rounds or 1, selRep.av or 0, fmtNum(selRep.dmgPerR or 0), fmtNum(selRep.dpav or 0)),
                                13, UE.TextAnchor.MiddleLeft, C.WHITE)
                            local ay = 122
                            for idx, a in ipairs(selRep.avatars or {}) do
                                if idx > 4 then break end
                                local col = BAR_COLORS[((idx - 1) % #BAR_COLORS) + 1]
                                mkText(root, "DAv" .. idx, 498, ay, 165, 24, a.name or "?", 14, UE.TextAnchor.MiddleLeft, C.WHITE)
                                mkBox(root, "DBg" .. idx, 668, ay + 6, 210, 12, UE.Color(0.03, 0.05, 0.09, 1))
                                mkBox(root, "DFl" .. idx, 668, ay + 6, math.max(3, math.floor(210 * math.min(1, (a.pct or 0) / 100.0))), 12, col)
                                mkText(root, "DVal" .. idx, 884, ay, 190, 24, string.format("%s (%.1f%%)", fmtNum(a.dmg or 0), a.pct or 0), 13, UE.TextAnchor.MiddleRight, C.GOLD)
                                ay = ay + 36
                            end
                        end

                        -- Right bottom: Side-by-Side Comparison
                        mkBox(root, "CmpBox", 482, 294, 606, 206, C.CARD)
                        local repA, repB = getReportByKey(cm.cmpA), getReportByKey(cm.cmpB)
                        mkText(root, "CmpHdr", 498, 304, 576, 26,
                            string.format("<color=#38BDF8><b>[A] %s</b></color>  vs  <color=#FDE047><b>[B] %s</b></color>",
                                getReportTitle(cm.cmpA, repA), getReportTitle(cm.cmpB, repB)), 14, UE.TextAnchor.MiddleLeft, C.WHITE)
                        if repA == nil or repB == nil then
                            mkText(root, "CmpHint", 498, 344, 560, 50,
                                "左のスロット一覧で [A] と [B] を選ぶと2編成を並べて比較できます。", 14, UE.TextAnchor.UpperLeft, C.MUTED)
                        else
                            local function diffTag(a, b, suffix, lowerBetter)
                                local d = (b or 0) - (a or 0)
                                local good = lowerBetter and (d < 0) or (d > 0)
                                local colHex = d == 0 and "#94A3B8" or (good and "#34D399" or "#FB7185")
                                local sign = d > 0 and "+" or ""
                                return string.format("<color=%s><b>%s%s%s</b></color>", colHex, sign, fmtNum(d), suffix or "")
                            end
                            local ratio = (repA.total or 0) > 0 and ((repB.total or 0) * 100.0 / repA.total) or 0
                            local cmpLines = {
                                string.format("総ダメージ:  %s vs %s  (%s / %.1f%%)", fmtNum(repA.total), fmtNum(repB.total), diffTag(repA.total, repB.total, "", false), ratio),
                                string.format("ラウンド平均: %s/R vs %s/R  (%s)", fmtNum(repA.dmgPerR), fmtNum(repB.dmgPerR), diffTag(repA.dmgPerR, repB.dmgPerR, "/R", false)),
                                string.format("DPAV:       %s vs %s  (%s)", fmtNum(repA.dpav), fmtNum(repB.dpav), diffTag(repA.dpav, repB.dpav, "", false)),
                                string.format("経過R / AV: %dR(%.1f) vs %dR(%.1f)  (%s)", repA.rounds or 1, repA.av or 0, repB.rounds or 1, repB.av or 0, diffTag(repA.rounds or 1, repB.rounds or 1, "R", true))
                            }
                            mkText(root, "CmpBody", 498, 338, 576, 130, table.concat(cmpLines, "\\n"), 14, UE.TextAnchor.UpperLeft, C.WHITE)
                        end
                        mkText(root, "CmpFoot", 498, 472, 576, 22,
                            "<size=12><color=#94A3B8>※名前付き保存はチャットで /dps save 1 黄泉パ （保存後自動更新）</color></size>", 12, UE.TextAnchor.MiddleLeft, C.MUTED)
                    end

                    local function ensureTabletUi()
                        if isAlive(cm.ui.tabCanvas) then return true end
                        local ok = pcall(function()
                            local old = UE.GameObject.Find("__BASSAPS_COMBAT_TABLET")
                            if old ~= nil then UE.Object.Destroy(old) end
                            local cgo = UE.GameObject("__BASSAPS_COMBAT_TABLET")
                            UE.Object.DontDestroyOnLoad(cgo)
                            local cv = cgo:AddComponent(typeof(UE.Canvas))
                            cv.renderMode = UE.RenderMode.ScreenSpaceOverlay
                            cv.sortingOrder = 31000
                            local sc = cgo:AddComponent(typeof(UI.CanvasScaler))
                            sc.uiScaleMode = UI.CanvasScaler.ScaleMode.ScaleWithScreenSize
                            sc.referenceResolution = UE.Vector2(1920, 1080)
                            sc.matchWidthOrHeight = 0.5
                            cgo:AddComponent(typeof(UI.GraphicRaycaster))

                            local dim = UE.GameObject("Backdrop")
                            dim.transform:SetParent(cgo.transform, false)
                            local drt = dim:AddComponent(typeof(UE.RectTransform))
                            drt.anchorMin = UE.Vector2(0, 0); drt.anchorMax = UE.Vector2(1, 1)
                            drt.offsetMin = UE.Vector2(0, 0); drt.offsetMax = UE.Vector2(0, 0)
                            local dimg = dim:AddComponent(typeof(UI.Image))
                            dimg.color = UE.Color(0.02, 0.03, 0.07, 0.52)
                            dimg.raycastTarget = true

                            local frame = UE.GameObject("TabletFrame")
                            frame.transform:SetParent(cgo.transform, false)
                            local frt = frame:AddComponent(typeof(UE.RectTransform))
                            frt.anchorMin = UE.Vector2(0.5, 0.5); frt.anchorMax = UE.Vector2(0.5, 0.5); frt.pivot = UE.Vector2(0.5, 0.5)
                            frt.sizeDelta = UE.Vector2(1148, 704)
                            local fimg = frame:AddComponent(typeof(UI.Image))
                            fimg.color = UE.Color(0.18, 0.48, 0.70, 0.88)
                            fimg.raycastTarget = true

                            local body = UE.GameObject("TabletBody")
                            body.transform:SetParent(frame.transform, false)
                            local brt = body:AddComponent(typeof(UE.RectTransform))
                            brt.anchorMin = UE.Vector2(0.5, 0.5); brt.anchorMax = UE.Vector2(0.5, 0.5); brt.pivot = UE.Vector2(0.5, 0.5)
                            brt.sizeDelta = UE.Vector2(1140, 696)
                            local bimg = body:AddComponent(typeof(UI.Image))
                            bimg.color = C.BG
                            bimg.raycastTarget = true

                            -- Header Bar
                            mkBox(body, "HeaderBg", 0, 0, 1140, 56, UE.Color(0.06, 0.09, 0.16, 1.0))
                            mkBox(body, "HeaderAccent", 0, 0, 1140, 3, C.ACCENT)
                            mkText(body, "Title", 20, 6, 460, 44,
                                "<color=#38BDF8><b>◆ BASSAPS PAD</b></color> <size=13><color=#94A3B8>戦闘解析・検証召喚・コマンドGUI</color></size>",
                                19, UE.TextAnchor.MiddleLeft, C.WHITE)
                            local _, tTxt = mkText(body, "Toast", 480, 10, 514, 36, cm.toastText or "", 13, UE.TextAnchor.MiddleRight, C.MUTED)
                            cm.ui.toastTxt = tTxt
                            mkBtn(body, "CloseBtn", 1006, 11, 114, 34, "× 閉じる", 14, UE.Color(0.55, 0.16, 0.22, 0.95), C.WHITE,
                                function() cm.setTabletOpen(false) end)

                            -- 5 Interactive Tabs
                            local tabTitles = { "1. 戦闘サマリー", "2. スキル・R別", "3. 5編成比較", "4. 検証エネミー作成", "5. コマンドGUI" }
                            cm.ui.tabImgs, cm.ui.tabTxts, cm.ui.tabLines = {}, {}, {}
                            for i = 1, 5 do
                                local tx = 26 + (i - 1) * 219
                                local _, _, tImg, tTxt2 = mkBtn(body, "TabBtn" .. i, tx, 64, 212, 40, tabTitles[i], 14, C.CARD, C.WHITE,
                                    function() cm.tabIdx = i; cm.refreshTablet() end)
                                local _, _, lImg = mkBox(body, "TabLine" .. i, tx, 101, 212, 3, C.ACCENT)
                                cm.ui.tabImgs[i] = tImg; cm.ui.tabTxts[i] = tTxt2; cm.ui.tabLines[i] = lImg
                            end

                            local cont = UE.GameObject("ContentRoot")
                            cont.transform:SetParent(body.transform, false)
                            local crt = cont:AddComponent(typeof(UE.RectTransform))
                            crt.anchorMin = UE.Vector2(0, 1); crt.anchorMax = UE.Vector2(0, 1); crt.pivot = UE.Vector2(0, 1)
                            crt.anchoredPosition = UE.Vector2(26, -116)
                            crt.sizeDelta = UE.Vector2(1088, 526)

                            -- Bottom Status Strip
                            mkBox(body, "FooterBg", 0, 662, 1140, 34, UE.Color(0.05, 0.08, 0.14, 1.0))
                            mkText(body, "FooterTxt", 20, 665, 1100, 28,
                                "<size=12><color=#64748B>F12 / /gui / /dps: タブレット開閉   |   F11: 戦闘中の敵実数値モニター   |   ESC: 閉じる   |   無限HP戦は「撤退」でも集計されます</color></size>",
                                12, UE.TextAnchor.MiddleLeft, C.MUTED)

                            cm.ui.tabCanvas = cgo
                            cm.ui.contentRoot = cont
                            cgo:SetActive(false)
                        end)
                        return ok and isAlive(cm.ui.tabCanvas)
                    end

                    function cm.refreshTablet()
                        if not ensureTabletUi() then return end
                        for i = 1, 5 do
                            local active = (cm.tabIdx == i)
                            pcall(function()
                                cm.ui.tabImgs[i].color = active and UE.Color(0.11, 0.22, 0.36, 1.0) or C.CARD
                                cm.ui.tabTxts[i].color = active and C.ACCENT or C.MUTED
                                cm.ui.tabLines[i].color = active and C.ACCENT or UE.Color(0, 0, 0, 0)
                            end)
                        end
                        if isAlive(cm.ui.toastTxt) then pcall(function() cm.ui.toastTxt.text = cm.toastText or "" end) end
                        clearChildren(cm.ui.contentRoot)
                        if cm.tabIdx == 1 then renderTab1(cm.ui.contentRoot)
                        elseif cm.tabIdx == 2 then renderTab2(cm.ui.contentRoot)
                        elseif cm.tabIdx == 3 then renderTab3(cm.ui.contentRoot)
                        elseif cm.tabIdx == 4 and cm._renderTab4 ~= nil then cm._renderTab4(cm.ui.contentRoot)
                        elseif cm.tabIdx == 5 and cm._renderTab5 ~= nil then cm._renderTab5(cm.ui.contentRoot) end
                    end

                    function cm.setTabletOpen(open)
                        local want = (open == true)
                        if want then
                            if not ensureTabletUi() then return end
                            if not cm.tabletOpen then
                                pcall(function()
                                    cm.prevCursorVis = UE.Cursor.visible
                                    cm.prevCursorLock = UE.Cursor.lockState
                                end)
                            end
                            cm.tabletOpen = true
                            cm.refreshTablet()
                            pcall(function()
                                cm.ui.tabCanvas:SetActive(true)
                                UE.Cursor.visible = true
                                UE.Cursor.lockState = UE.CursorLockMode.None
                            end)
                        else
                            local wasOpen = cm.tabletOpen
                            cm.tabletOpen = false
                            if isAlive(cm.ui.tabCanvas) then pcall(function() cm.ui.tabCanvas:SetActive(false) end) end
                            if wasOpen then
                                pcall(function()
                                    if cm.prevCursorVis ~= nil then UE.Cursor.visible = cm.prevCursorVis end
                                    if cm.prevCursorLock ~= nil then UE.Cursor.lockState = cm.prevCursorLock end
                                end)
                            end
                        end
                    end
                end)
                """;
    }

    /** Part 3: Tab 4 (Visual /sim Custom Enemy Builder incl. Infinite HP) + Tab 5 (1-Click Command GUI). */
    public static String buildCombatCommandGuiLua() {
        return """
                pcall(function()
                    local UE = CS.UnityEngine
                    local cm = rawget(_G, "__BASSAPS_COMBAT")
                    if cm == nil then return end

                    cm.simDraft = cm.simDraft or {
                        enemy = "dummy",
                        count = 1,
                        lv = 90,
                        hp = "inf",
                        atk = "0",
                        rounds = 5,
                        res = "default",
                        weak = { all = true },
                        spd = "0",
                        tough = "0"
                    }

                    local function buildSimCmd(mode)
                        local d = cm.simDraft
                        local p = { "/sim", "enemy=" .. tostring(d.enemy), "count=" .. tostring(d.count), "lv=" .. tostring(d.lv) }
                        if d.hp == "inf" then p[#p + 1] = "hp=inf"
                        elseif d.hp ~= "default" then p[#p + 1] = "hp=" .. tostring(d.hp)
                        else p[#p + 1] = "hp=0" end
                        p[#p + 1] = "atk=" .. tostring(d.atk)
                        p[#p + 1] = "rounds=" .. tostring(d.rounds)
                        if d.res == "default" then p[#p + 1] = "res=reset"
                        else p[#p + 1] = "res=" .. tostring(d.res) end

                        if d.weak.default then p[#p + 1] = "weak=default"
                        elseif d.weak.all then p[#p + 1] = "weak=all"
                        else
                            local ws = {}
                            for _, k in ipairs({"phys","fire","ice","thunder","wind","quantum","imaginary"}) do
                                if d.weak[k] then ws[#ws + 1] = k end
                            end
                            p[#p + 1] = #ws > 0 and ("weak=" .. table.concat(ws, ",")) or "weak=none"
                        end
                        if d.spd ~= "0" then p[#p + 1] = "spd=" .. tostring(d.spd) else p[#p + 1] = "spd=0" end
                        if d.tough ~= "0" then p[#p + 1] = "tough=" .. tostring(d.tough) else p[#p + 1] = "tough=0" end
                        if mode == "arena" then p[#p + 1] = "arena" else p[#p + 1] = "spawn" end
                        return table.concat(p, " ")
                    end

                    -- Tab 4: Visual /sim Custom Enemy Builder (including Infinite HP!)
                    cm._renderTab4 = function(root)
                        local C = cm._C
                        local mkBox, mkText, mkBtn = cm._mkBox, cm._mkText, cm._mkBtn
                        local d = cm.simDraft

                        local function optRow(y, title, opts, curVal, onPick, btnW)
                            mkText(root, "Lbl_" .. y, 8, y + 4, 130, 26, "<color=#94A3B8><b>" .. title .. "</b></color>", 14, UE.TextAnchor.MiddleLeft, C.MUTED)
                            local x = 142
                            local bw = btnW or 86
                            for i, o in ipairs(opts) do
                                local active = (tostring(curVal) == tostring(o[1]))
                                local bg = active and (o[3] or C.ACCENT) or C.CARD2
                                local tc = active and C.DARK or C.WHITE
                                mkBtn(root, "O_" .. y .. "_" .. i, x, y, bw, 32, o[2], 13, bg, tc, function()
                                    onPick(o[1]); cm.refreshTablet()
                                end)
                                x = x + bw + 6
                            end
                        end

                        mkBox(root, "BuilderBg", 0, 0, 1088, 396, C.CARD)
                        optRow(12, "敵の種類", {
                            {"dummy","カカシ"}, {"elite","エリート"}, {"kafka","カフカ"}, {"cocolia","カカリア"}, {"svarog","スヴァローグ"},
                            {"deer","玄鹿"}, {"hoolay","呼雷"}, {"argenti","アルジェンティ"}, {"flame","フレイム"}, {"zandar","ザンダー"}
                        }, d.enemy, function(v) d.enemy = v end, 88)

                        optRow(54, "敵の数", {
                            {1,"1体"}, {2,"2体"}, {3,"3体"}, {4,"4体"}, {5,"5体"}
                        }, d.count, function(v) d.count = v end, 76)

                        optRow(96, "敵レベル", {
                            {70,"Lv.70"}, {80,"Lv.80"}, {90,"Lv.90"}, {95,"Lv.95"}
                        }, d.lv, function(v) d.lv = v end, 84)

                        optRow(138, "体力 (HP)", {
                            {"inf","∞ 無限HP", C.GOLD}, {"default","標準"}, {"1m","100万"}, {"5m","500万"}, {"10m","1000万"}, {"50m","5000万"}, {"100m","1億"}
                        }, d.hp, function(v) d.hp = v end, 98)

                        optRow(180, "敵攻撃力", {
                            {"0","0 (無抵抗)", C.GREEN}, {"0.5","0.5倍"}, {"1","標準 (1.0)"}, {"1.5","1.5倍"}, {"2","2.0倍"}
                        }, d.atk, function(v) d.atk = v end, 102)

                        optRow(222, "ラウンド制限", {
                            {0,"無制限"}, {3,"3R"}, {5,"5R"}, {8,"8R"}, {10,"10R"}
                        }, d.rounds, function(v) d.rounds = v end, 84)

                        optRow(264, "全属性耐性", {
                            {"default","標準"}, {"-20","-20%"}, {"0","0%"}, {"20","+20%"}, {"40","+40%"}, {"60","+60%"}
                        }, d.res, function(v) d.res = v end, 84)

                        -- Multi-toggle Weaknesses row
                        mkText(root, "LblWeak", 8, 310, 130, 26, "<color=#94A3B8><b>弱点 (複数可)</b></color>", 14, UE.TextAnchor.MiddleLeft, C.MUTED)
                        local wx = 142
                        local wOpts = {
                            {"default","標準"}, {"all","全属性"}, {"phys","物理"}, {"fire","炎"}, {"ice","氷"},
                            {"thunder","雷"}, {"wind","風"}, {"quantum","量子"}, {"imaginary","虚数"}
                        }
                        for i, w in ipairs(wOpts) do
                            local k = w[1]
                            local on = d.weak[k] == true
                            mkBtn(root, "W_" .. i, wx, 306, 78, 32, w[2], 13, on and C.ACCENT or C.CARD2, on and C.DARK or C.WHITE, function()
                                if k == "default" or k == "all" then
                                    d.weak = {}; d.weak[k] = true
                                else
                                    d.weak.default = nil; d.weak.all = nil
                                    d.weak[k] = not d.weak[k]
                                end
                                cm.refreshTablet()
                            end)
                            wx = wx + 84
                        end

                        -- Speed & Toughness compact row
                        mkText(root, "LblST", 8, 352, 130, 26, "<color=#94A3B8><b>速度 / 靭性</b></color>", 14, UE.TextAnchor.MiddleLeft, C.MUTED)
                        local sx = 142
                        for i, sp in ipairs({{"0","SPD標準"},{"100","SPD100"},{"134","SPD134"},{"160","SPD160"}}) do
                            local on = (tostring(d.spd) == sp[1])
                            mkBtn(root, "Sp_" .. i, sx, 348, 86, 32, sp[2], 12, on and C.ACCENT or C.CARD2, on and C.DARK or C.WHITE,
                                function() d.spd = sp[1]; cm.refreshTablet() end)
                            sx = sx + 92
                        end
                        sx = sx + 16
                        for i, tg in ipairs({{"0","靭性標準"},{"60","靭性60"},{"120","靭性120"},{"240","靭性240"},{"480","靭性480"}}) do
                            local on = (tostring(d.tough) == tg[1])
                            mkBtn(root, "Tg_" .. i, sx, 348, 82, 32, tg[2], 12, on and C.GREEN or C.CARD2, on and C.DARK or C.WHITE,
                                function() d.tough = tg[1]; cm.refreshTablet() end)
                            sx = sx + 88
                        end

                        -- Preview strip + Big Launch Buttons
                        local preview = buildSimCmd("spawn")
                        mkBox(root, "PrevBg", 0, 406, 1088, 38, UE.Color(0.05, 0.08, 0.14, 0.98))
                        mkText(root, "PrevTxt", 14, 410, 1060, 30, "<color=#94A3B8>生成コマンド:</color> <color=#BAE6FD>" .. preview .. "</color>", 13, UE.TextAnchor.MiddleLeft, C.WHITE)

                        mkBtn(root, "GoSpawn", 0, 454, 300, 50, "★ この設定で目の前に召喚！", 16, UE.Color(0.14, 0.52, 0.78, 1.0), C.WHITE,
                            function() cm.execCmd(buildSimCmd("spawn"), true) end)
                        mkBtn(root, "GoArena", 312, 454, 290, 50, "⚡ アリーナ移動＋召喚", 16, UE.Color(0.14, 0.52, 0.36, 1.0), C.WHITE,
                            function() cm.execCmd(buildSimCmd("arena"), true) end)
                        mkBtn(root, "GoInf", 614, 454, 270, 50, "∞ 無限HPカカシ即召喚", 16, UE.Color(0.72, 0.50, 0.10, 1.0), C.WHITE,
                            function() cm.execCmd("/sim inf", true) end)
                        mkBtn(root, "GoReset", 896, 454, 192, 50, "↺ 設定リセット", 14, C.CARD2, C.WHITE,
                            function()
                                cm.simDraft = { enemy="dummy", count=1, lv=90, hp="inf", atk="0", rounds=5, res="default", weak={all=true}, spd="0", tough="0" }
                                cm.execCmd("/sim reset", false)
                                cm.refreshTablet()
                            end)
                    end

                    -- Tab 5: One-Click Command GUI Center
                    cm._renderTab5 = function(root)
                        local C = cm._C
                        local mkBox, mkText, mkBtn = cm._mkBox, cm._mkText, cm._mkBtn

                        local function makeSection(x, y, w, h, title, colHex, btns)
                            mkBox(root, "Sec_" .. x .. "_" .. y, x, y, w, h, C.CARD)
                            mkText(root, "SecH_" .. x .. "_" .. y, x + 16, y + 10, w - 32, 26,
                                "<color=" .. colHex .. "><b>◆ " .. title .. "</b></color>", 15, UE.TextAnchor.MiddleLeft, C.WHITE)
                            local cols = 2
                            local bw = math.floor((w - 42) / cols)
                            for i, b in ipairs(btns) do
                                local r = math.floor((i - 1) / cols)
                                local c = (i - 1) % cols
                                local bx = x + 16 + c * (bw + 10)
                                local by = y + 46 + r * 48
                                mkBtn(root, "Cmd_" .. x .. "_" .. y .. "_" .. i, bx, by, bw, 40, b[1], 14, b[3] or C.CARD2, C.WHITE, function()
                                    if type(b[2]) == "function" then b[2]() else cm.execCmd(b[2], b[4] == true) end
                                end)
                            end
                        end

                        makeSection(0, 0, 536, 248, "戦闘・回復・開拓力", "#34D399", {
                            { "HP 全回復 (/heal)", "/heal", UE.Color(0.12, 0.40, 0.30, 0.95) },
                            { "EP 満タン (/energy)", "/energy", UE.Color(0.12, 0.38, 0.52, 0.95) },
                            { "秘技P 満タン (/refill)", "/refill", UE.Color(0.32, 0.24, 0.52, 0.95) },
                            { "開拓力 MAX (/stamina full)", "/stamina full" },
                            { "開拓力消費 OFF", "/stamina off" },
                            { "開拓力消費 ON", "/stamina on" },
                            { "検証アリーナ移動 (/sim arena)", "/sim arena", UE.Color(0.16, 0.44, 0.62, 0.95), true },
                            { "スタック解除 (/unstuck)", "/unstuck", nil, true }
                        })

                        makeSection(552, 0, 536, 248, "育成・アイテム・常時略伝", "#FDE047", {
                            { "現在編成 MAX (/maxavatar team)", "/maxavatar team", UE.Color(0.55, 0.38, 0.10, 0.95) },
                            { "全キャラ MAX (/maxavatar all)", "/maxavatar all", UE.Color(0.50, 0.32, 0.12, 0.95) },
                            { "遺物合成素材一括 (/craft)", "/craft" },
                            { "星玉＆チケ +16000 (/jade)", "/jade 16000" },
                            { "壁紙・スキン全解放 (/cosmetic)", "/cosmetic" },
                            { "常時略伝 4種解放 (/memoir)", "/memoir unlock" },
                            { "全キャラ付与 (/giveall avatars)", "/giveall avatars" },
                            { "全光円錐付与 (/giveall lightcones)", "/giveall lightcones" }
                        })

                        makeSection(0, 262, 536, 246, "ガチャ限定ピックアップ切替", "#F472B6", {
                            { "4.7 前半PU (/gacha preset 4.7)", "/gacha preset 4.7", UE.Color(0.45, 0.20, 0.38, 0.95) },
                            { "4.7 後半PU (/gacha preset 4.7b)", "/gacha preset 4.7b", UE.Color(0.45, 0.20, 0.38, 0.95) },
                            { "4.6 限定PU (/gacha preset 4.6)", "/gacha preset 4.6" },
                            { "Fate コラボ (/gacha preset fate)", "/gacha preset fate" },
                            { "4.5 限定PU (/gacha preset 4.5)", "/gacha preset 4.5" },
                            { "3.7 限定PU (/gacha preset 3.7)", "/gacha preset 3.7" },
                            { "ガチャ設定確認 (/gacha)", "/gacha" },
                            { "ガチャ初期リセット (/gacha reset)", "/gacha reset" }
                        })

                        makeSection(552, 262, 536, 246, "表示・解析・撮影ツール", "#38BDF8", {
                            { "敵実数値モニター: " .. (cm.monitorEnabled and "ON" or "OFF"), function()
                                cm.execCmd("/dps monitor " .. (cm.monitorEnabled and "off" or "on"), false)
                                cm.setMonitorEnabled(not cm.monitorEnabled)
                                cm.refreshTablet()
                            end, UE.Color(0.14, 0.36, 0.56, 0.95) },
                            { "戦闘後タブレット自動表示: " .. (cm.autoOpen and "ON" or "OFF"), function()
                                cm.autoOpen = not cm.autoOpen
                                cm.execCmd("/dps popup " .. (cm.autoOpen and "on" or "off"), false)
                                cm.refreshTablet()
                            end, UE.Color(0.14, 0.36, 0.56, 0.95) },
                            { "UI 非表示切替 (/hideui / F10)", "/hideui", nil, true },
                            { "クイック操作盤 (/panel / F9)", "/panel on", nil, true },
                            { "フリーカメラ切替 (/freecam / F8)", "/freecam", nil, true },
                            { "ノークリップ切替 (/noclip / F6)", "/noclip", nil, true },
                            { "FPS 上限解放 (/fps max)", "/fps max" },
                            { "全演出・ツール解除 (/panel reset)", "/panel reset" }
                        })
                    end
                end)
                """;
    }
}
