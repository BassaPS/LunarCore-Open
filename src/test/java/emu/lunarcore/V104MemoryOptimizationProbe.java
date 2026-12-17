package emu.lunarcore;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import emu.lunarcore.data.GameData;
import emu.lunarcore.data.ResourceLoader;
import emu.lunarcore.data.config.FloorInfo;
import emu.lunarcore.data.config.GroupInfo;
import emu.lunarcore.data.config.PropInfo;
import emu.lunarcore.data.excel.StageExcel;
import emu.lunarcore.game.challenge.peak.ChallengePeakGameData;

/**
 * Automated verification probe for V104 Low-Memory Optimization:
 *  - Streaming Gson Excel loader parity (no full-DOM double allocation)
 *  - StageExcel compact monsterWaves + released MonsterList
 *  - Lazy FloorInfo index + bounded LRU cache + PropInfo ValueSource cleanup
 *  - ChallengePeakGameData lazy 301xx arena derivation
 *  - Shared startup Reflections lifecycle + low live-heap assertion
 */
public final class V104MemoryOptimizationProbe {
    private static int checks = 0;

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAILED: " + msg);
        checks++;
    }

    public static void main(String[] args) throws Exception {
        LunarCore.configureLowMemoryNettyDefaults();
        check("2".equals(System.getProperty("io.netty.allocator.numDirectArenas")), "Netty numDirectArenas defaults to 2");
        check("8".equals(System.getProperty("io.netty.allocator.maxOrder")), "Netty maxOrder defaults to 8");

        var cfg = LunarCore.getConfig();
        cfg.resourceDir = System.getProperty("lunarcore.resources",
                "E:/privateserver/HSR-server/StarRail_4.7.dev/DUMP/Resources");

        var r1 = LunarCore.getStartupReflections();
        var r2 = LunarCore.getStartupReflections();
        check(r1 != null && r1 == r2, "Startup Reflections instance is shared");

        ResourceLoader.loadAll();

        // 1. Verify streaming Excel counts match full 4.7.54 tables
        check(GameData.getPlaneEventExcelMap().size() == 81158, "PlaneEventExcel count=81158 (actual=" + GameData.getPlaneEventExcelMap().size() + ")");
        check(GameData.getStageExcelMap().size() == 30714, "StageExcel count=30714 (actual=" + GameData.getStageExcelMap().size() + ")");
        check(GameData.getAvatarExcelMap().size() == 126, "AvatarExcel count=126");
        check(GameData.getMonsterExcelMap().size() == 2824, "MonsterExcel count=2824");
        check(GameData.getItemExcelMap().size() == 5674, "ItemExcel count=5674");
        check(GameData.getMapEntranceExcelMap().size() == 960, "MapEntranceExcel count=960");
        check(GameData.getRewardExcelMap().size() == 9542, "RewardExcel count=9542");
        check(GameData.getMazeBuffExcelMap().size() == 5955, "MazeBuffExcel count=5955 (actual=" + GameData.getMazeBuffExcelMap().size() + ")");

        // 2. Verify StageExcel released MonsterList after building compact monsterWaves
        Field monsterListField = StageExcel.class.getDeclaredField("MonsterList");
        monsterListField.setAccessible(true);
        StageExcel sampleStage = GameData.getStageExcelMap().get(2011110);
        check(sampleStage != null, "Clean sandbox stage 2011110 loaded");
        check(!sampleStage.getMonsterWaves().isEmpty(), "Stage 2011110 monsterWaves populated");
        check(monsterListField.get(sampleStage) == null, "StageExcel.MonsterList cleared for GC");

        // 3. Verify lazy FloorInfo index (0 floors eagerly loaded at startup!)
        check(GameData.getFloorCacheLimit() == GameData.DEFAULT_FLOOR_CACHE_LIMIT, "Default FloorInfo LRU cache limit=48");
        check(GameData.getIndexedFloorKeys().size() >= 700, "Indexed >= 700 floor files (actual=" + GameData.getIndexedFloorKeys().size() + ")");
        check(GameData.getFloorInfos().isEmpty(), "Eager floorInfos map stays empty in lazy mode");
        check(GameData.getCachedFloorCount() == 0, "0 floors loaded in RAM immediately after startup");

        // 4. Verify on-demand FloorInfo loading + PropInfo ValueSource cleanup
        FloorInfo startFloor = GameData.getFloorInfo(20001, 20001001);
        check(startFloor != null, "Lazy load P20001_F20001001 succeeded");
        check(!startFloor.getGroups().isEmpty(), "Lazy loaded floor has groups");
        check(startFloor.getStartAnchorInfo() != null, "Lazy loaded floor has start anchor");
        int propsChecked = 0;
        for (GroupInfo g : startFloor.getGroups().values()) {
            if (g.getPropList() == null) continue;
            for (PropInfo p : g.getPropList()) {
                check(p.getValueSource() == null, "PropInfo.ValueSource cleared for GC");
                check(p.getInitLevelGraph() == null, "PropInfo.InitLevelGraph cleared for GC");
                propsChecked++;
            }
        }
        check(propsChecked > 0, "Verified PropInfo cleanup on " + propsChecked + " props");

        // 5. Verify bounded LRU eviction and transparent reload
        GameData.clearLazyFloorCache();
        GameData.setFloorCacheLimit(3);
        Set<String> seenKeys = new LinkedHashSet<>();
        List<int[]> floorPairs = new ArrayList<>();
        for (var e : GameData.getMapEntranceExcelMap().values()) {
            String k = "P" + e.getPlaneID() + "_F" + e.getFloorID();
            if (GameData.getIndexedFloorKeys().contains(k) && seenKeys.add(k)) {
                floorPairs.add(new int[]{e.getPlaneID(), e.getFloorID()});
                if (floorPairs.size() >= 5) break;
            }
        }
        check(floorPairs.size() == 5, "Collected 5 distinct indexed floors");
        for (int[] pf : floorPairs) {
            FloorInfo fl = GameData.getFloorInfo(pf[0], pf[1]);
            check(fl != null, "Loaded floor P" + pf[0] + "_F" + pf[1]);
        }
        check(GameData.getCachedFloorCount() == 3, "LRU cache bounded to 3 entries (actual=" + GameData.getCachedFloorCount() + ")");
        // Reload evicted first floor seamlessly
        FloorInfo reloaded = GameData.getFloorInfo(floorPairs.get(0)[0], floorPairs.get(0)[1]);
        check(reloaded != null && !reloaded.getGroups().isEmpty(), "Evicted floor reloaded seamlessly");
        check(GameData.getCachedFloorCount() == 3, "LRU cache still bounded to 3 after reload");

        // Restore default limit
        GameData.setFloorCacheLimit(GameData.DEFAULT_FLOOR_CACHE_LIMIT);
        GameData.clearLazyFloorCache();

        // 6. Verify ChallengePeakGameData still derives arenas using lazy FloorInfo
        var groups = ChallengePeakGameData.groups();
        check(groups != null && !groups.isEmpty(), "ChallengePeakGameData has groups=" + (groups == null ? 0 : groups.size()));
        int resolvedArenas = 0;
        for (var g : groups) {
            if (ChallengePeakGameData.arena(g.BossLevelID) != null) resolvedArenas++;
        }
        check(resolvedArenas > 0, "ChallengePeakGameData resolved boss arenas=" + resolvedArenas);
        check(GameData.getCachedFloorCount() <= GameData.DEFAULT_FLOOR_CACHE_LIMIT, "Peak arena derivation did not bloat FloorInfo cache");

        // 7. Release startup Reflections and verify low live heap
        GameData.clearLazyFloorCache();
        LunarCore.clearStartupReflections();
        System.gc();
        Thread.sleep(250);
        System.gc();
        Thread.sleep(250);
        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
        check(usedMb < 75, "Post-startup live heap < 75MB (actual=" + usedMb + "MB)");

        System.out.println("V104MemoryOptimizationProbe PASS checks=" + checks + " liveHeapMB=" + usedMb);
    }
}
