package emu.lunarcore.game.rogue.chess;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import emu.lunarcore.GameConstants;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.player.BasePlayerManager;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus;
import emu.lunarcore.proto.ExtraLineupTypeOuterClass.ExtraLineupType;

/**
 * Unified server-side manager for:
 * - Simulated Universe: Swarm Disaster (宇宙の蝗害 / 繁殖, AreaID 101..205)
 * - Simulated Universe: Gold and Gears (黄金と機械, AreaID 301..405)
 */
public class ChessRogueManager extends BasePlayerManager {
    private static final int DEFAULT_CHESS_STAGE_ID = 2001101;
    private static final int SWARM_BOSS_STAGE_ID = 2001201;

    private final ChessRogueProgress progress;

    public ChessRogueManager(Player player, ChessRogueProgress progress) {
        super(player);
        this.progress = progress;
    }

    public ChessRogueProgress getProgress() {
        return progress;
    }

    /** Starts a new Swarm Disaster or Gold & Gears run. */
    public ChessRogueProgress.ActiveRun startRun(NativeChessRogue4752.StartRequest req) {
        var gd = ChessRogueGameData.get();
        var area = gd.areas().get(req.areaId());
        if (area == null) return null;

        boolean isNous = area.isNous();
        var run = new ChessRogueProgress.ActiveRun();
        run.setActive(true);
        run.setNous(isNous);
        run.setAreaId(area.areaId());
        run.setAeonId(req.aeonId() > 0 ? req.aeonId() : (isNous ? 1 : 1));
        run.setBannedAeonIds(new ArrayList<>(req.bannedAeonIds()));
        run.setConundrumIds(new ArrayList<>(req.conundrumIds()));

        // Lineup setup (fallback to current lineup if empty)
        List<Integer> avatars = new ArrayList<>(req.avatarIds());
        if (avatars.isEmpty() && getPlayer().getCurrentLineup() != null) {
            avatars.addAll(getPlayer().getCurrentLineup().getAvatars());
        }
        run.setLineupAvatarIds(avatars);

        // Spec §2.3 & §3.5: initial countdown 13 (+2 if Swarm Abundance 7pt, -1 if Conundrum Extra Lv4)
        int countdown = 13;
        if (!isNous && progress.getSwarmAeonPoints().getOrDefault(6, 0) >= 7) {
            countdown += 2;
        }
        boolean extraLv4 = req.conundrumIds().stream().anyMatch(id -> id == 204 || id == 104);
        int rerolls = 1;
        int fragments = 100;
        if (isNous && extraLv4) {
            countdown = Math.max(1, countdown - 1);
            rerolls = 0;
            fragments = 0;
        }
        int cheats = (!isNous && progress.getSwarmAeonPoints().getOrDefault(2, 0) >= 7) || isNous ? 1 : 0;

        run.setCountdown(countdown);
        run.setInterferenceLevel(0);
        run.setCognitionValue(0);
        run.setSwarmAlertLevel(0);
        run.setRerollCount(rerolls);
        run.setCheatCount(cheats);
        run.setFragments(fragments);

        // Dice configuration (Audience Dice for Swarm, Custom Dice for Gold & Gears)
        if (isNous) {
            int branchId = req.diceBranchId() > 0 ? req.diceBranchId()
                    : gd.nousDiceBranches().keySet().stream().findFirst().orElse(101);
            run.setDiceBranchId(branchId);
            var branch = gd.nousDiceBranches().get(branchId);
            List<Integer> faces = progress.getCustomDiceFaces().get(branchId);
            if (faces == null || faces.isEmpty()) {
                faces = branch != null ? new ArrayList<>(branch.defaultSurfaces()) : new ArrayList<>(List.of(2001, 2002, 2003, 2004, 2005, 2006));
            }
            run.setDiceFaces(new ArrayList<>(faces));
        } else {
            run.setDiceBranchId(run.getAeonId());
            List<Integer> swarmFaces = new ArrayList<>();
            var allSwarm = gd.swarmDiceSurfaces();
            for (int i = 0; i < Math.min(6, allSwarm.size()); i++) swarmFaces.add(allSwarm.get(i));
            run.setDiceFaces(swarmFaces);
        }

        // Apply Path initial MazeBuff if defined
        var aeonMap = isNous ? gd.nousAeons() : gd.swarmAeons();
        var aeon = aeonMap.get(run.getAeonId());
        if (aeon != null && aeon.mazeBuffId() > 0) {
            run.getBuffs().put(aeon.mazeBuffId(), 1);
        }

        // Build Plane I honeycomb board
        run.setLayerIndex(0);
        int layerId = area.layerIds().isEmpty() ? area.areaId() * 10 + 1 : area.layerIds().get(0);
        buildHoneycombLayer(run, layerId, 0);

        // Configure Rogue extra lineup
        if (getPlayer().getLineupManager() != null) {
            var rogueLineup = getPlayer().getLineupManager().getExtraLineupByType(ExtraLineupType.LINEUP_ROGUE_VALUE);
            if (rogueLineup != null && !avatars.isEmpty()) {
                rogueLineup.replace(avatars);
                rogueLineup.forEachAvatar(av -> {
                    av.setCurrentHp(rogueLineup, 10000);
                    av.setCurrentSp(rogueLineup, av.getMaxSp() / 2);
                });
                rogueLineup.setMp(rogueLineup.getMaxMp());
            }
        }

        progress.setActiveRun(run);
        getPlayer().save();
        return run;
    }

    /**
     * Builds a honeycomb board matching exact spec cell counts:
     * - Swarm Disaster: Plane I=13, Plane II=24, Plane III=8
     * - Gold and Gears: Plane I=16, Plane II=24, Plane III=8
     */
    private void buildHoneycombLayer(ChessRogueProgress.ActiveRun run, int layerId, int layerIdx) {
        int totalCells;
        if (layerIdx == 0) totalCells = run.isNous() ? 16 : 13;
        else if (layerIdx == 1) totalCells = 24;
        else totalCells = 8;

        int cols = layerIdx == 0 ? 5 : (layerIdx == 1 ? 7 : 4);
        int rows = Math.max(2, (int) Math.ceil((double) totalCells / cols));
        run.setLayerId(layerId);
        run.setBoardWidth(cols);
        run.setBoardHeight(rows);
        run.setLayerBossDefeated(false);

        List<ChessRogueProgress.BoardCell> cells = new ArrayList<>();
        for (int i = 0; i < totalCells; i++) {
            int cellId = (layerIdx + 1) * 100 + (i + 1);
            int x = (i * cols) / totalCells;
            int y = i % rows;
            boolean isStart = (i == 0);
            boolean isBoss = (i == totalCells - 1);
            int cellType = pickCellType(run.isNous(), layerIdx, i, totalCells);
            int beacon = (isStart || isBoss) ? 0 : pickBeacon(run.isNous(), i);
            var cell = new ChessRogueProgress.BoardCell(cellId, cellId, x, y, cellType, beacon, isStart);
            if (isStart) cell.setVisited(true);
            cells.add(cell);
        }

        // Link forward edges so player always has a valid DAG from cell 0 to boss cell (totalCells - 1)
        for (int i = 0; i < totalCells - 1; i++) {
            var cur = cells.get(i);
            cur.getNextCellIds().add(cells.get(i + 1).getId());
            if (i + 2 < totalCells) {
                cur.getNextCellIds().add(cells.get(i + 2).getId());
            }
        }
        // Unlock immediate neighbors of start cell
        for (int nextId : cells.get(0).getNextCellIds()) {
            cells.stream().filter(c -> c.getId() == nextId).findFirst().ifPresent(c -> c.setUnlocked(true));
        }

        run.setCells(cells);
        run.setCurrentCellId(cells.get(0).getId());
        run.setSelectedCellId(cells.get(0).getId());
    }

    private int pickCellType(boolean isNous, int layerIdx, int index, int total) {
        if (index == 0) return 1; // Empty start
        if (index == total - 1) return isNous ? 4 : (layerIdx == 2 ? 12 : 4); // Boss / Swarm Boss
        if (index == total - 2) return 8; // Rest before boss
        int mod = index % 9;
        return switch (mod) {
            case 1 -> 2; // Combat
            case 2 -> isNous ? 13 : 10; // AbnormalEvent (Nous) / SwarmCombat (Swarm)
            case 3 -> 5; // Event
            case 4 -> 3; // Elite
            case 5 -> isNous ? 14 : 11; // SelfCognition (Nous) / SwarmEvent (Swarm)
            case 6 -> 6; // Bonus
            case 7 -> 9; // Shop/Transaction
            case 8 -> 7; // Adventure
            default -> 2;
        };
    }

    private int pickBeacon(boolean isNous, int index) {
        if (index % 4 == 0) return 1; // Enhanced
        if (index % 5 == 0) return 2; // Mutation
        if (index % 7 == 0) return 3; // Blessing Trotter
        if (isNous && index % 6 == 0) return 5; // Double (Nous)
        return 0;
    }

    public boolean selectCell(int cellId) {
        var run = progress.getActiveRun();
        if (run == null || !run.isActive()) return false;
        var cell = findCell(run, cellId);
        if (cell == null) return false;

        // Spec §2.3: Countdown decrements by 1 per move; when <= 0, Planar Disarray (干渉レベル) rises +1
        if (run.getCountdown() > 0) {
            run.setCountdown(run.getCountdown() - 1);
        } else {
            run.setInterferenceLevel(run.getInterferenceLevel() + 1);
        }

        run.setSelectedCellId(cellId);
        run.setCurrentCellId(cellId);
        cell.setUnlocked(true);
        cell.setVisited(true);
        run.setClearedCellsCount(run.getClearedCellsCount() + 1);

        // Unlock adjacent cells
        for (int nid : cell.getNextCellIds()) {
            var next = findCell(run, nid);
            if (next != null) next.setUnlocked(true);
        }
        getPlayer().save();
        return true;
    }

    public ChessRogueProgress.ActiveRun enterCell(int cellId, int selectCellId) {
        var run = progress.getActiveRun();
        if (run == null || !run.isActive()) return null;
        int targetId = cellId > 0 ? cellId : (selectCellId > 0 ? selectCellId : run.getSelectedCellId());
        var cell = findCell(run, targetId);
        if (cell == null) return run;

        if (!cell.isVisited()) {
            selectCell(targetId);
        }

        // Apply cell-specific gameplay rewards & mechanics
        int type = cell.getCellType();
        if (type == 11) {
            // Swarm Event raises alert level 1->3
            run.setSwarmAlertLevel(Math.min(3, run.getSwarmAlertLevel() + 1));
            run.setFragments(run.getFragments() + 80);
        } else if (type == 14) {
            // Self-Cognition room shifts cognition towards 0 (keeps inside recognition zone)
            int delta = run.getCognitionValue() > 0 ? -10 : 10;
            run.setCognitionValue(Math.max(-40, Math.min(40, run.getCognitionValue() + delta)));
            run.setFragments(run.getFragments() + 60);
        } else if (type == 6 || type == 7 || type == 8 || type == 9 || type == 5 || type == 13) {
            run.setFragments(run.getFragments() + (cell.getBeaconType() == 5 ? 160 : 80));
        } else if (type == 4 || type == 12) {
            // Boss room: mark layer boss defeated (and launch real battle if stage exists & not already in battle)
            run.setLayerBossDefeated(true);
            run.setFragments(run.getFragments() + 150);
            if (run.isNous() && run.getLayerIndex() == 1 && run.getExtrapolationPathId() == 0) {
                run.setExtrapolationPathId(2); // Boss Extrapolation set on Plane II
            }
        } else if (type == 2 || type == 3 || type == 10) {
            run.setFragments(run.getFragments() + (type == 3 ? 120 : 60));
        }

        // Reset dice state so player can roll after entering a cell
        run.setDiceStatus(0);
        getPlayer().save();
        return run;
    }

    /** Optional real battle launcher for ChessRogue combat/boss cells. */
    public Battle startCellBattle(boolean isBoss) {
        var run = progress.getActiveRun();
        if (run == null || !run.isActive() || getPlayer().isInBattle()) return null;
        int stageId = isBoss ? SWARM_BOSS_STAGE_ID : DEFAULT_CHESS_STAGE_ID;
        var stage = GameData.getStageExcelMap().get(stageId);
        if (stage == null && GameData.getStageExcelMap().size() > 0) {
            stage = GameData.getStageExcelMap().iterator().next();
        }
        if (stage == null) return null;
        Battle battle = new Battle(getPlayer(), getPlayer().getCurrentLineup(), stage);
        for (var e : run.getBuffs().entrySet()) {
            battle.addBuff(e.getKey());
        }
        battle.setOnFinish(b -> {
            if (b.getResult() == BattleEndStatus.BATTLE_END_WIN) {
                if (isBoss) run.setLayerBossDefeated(true);
                run.setFragments(run.getFragments() + (isBoss ? 150 : 60));
                getPlayer().save();
            }
        });
        getPlayer().setBattle(battle);
        return battle;
    }

    public ChessRogueProgress.ActiveRun rollDice() {
        var run = progress.getActiveRun();
        if (run == null || !run.isActive()) return null;
        List<Integer> pool = run.getDiceFaces();
        int rolled = (pool == null || pool.isEmpty()) ? 2001 : pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
        run.setLastRolledSurfaceId(rolled);
        run.setDiceStatus(1);
        getPlayer().save();
        return run;
    }

    public ChessRogueProgress.ActiveRun rerollDice() {
        var run = progress.getActiveRun();
        if (run == null || !run.isActive() || run.getRerollCount() <= 0) return null;
        run.setRerollCount(run.getRerollCount() - 1);
        return rollDice();
    }

    public ChessRogueProgress.ActiveRun cheatRoll(int surfaceId) {
        var run = progress.getActiveRun();
        if (run == null || !run.isActive() || run.getCheatCount() <= 0) return null;
        run.setCheatCount(run.getCheatCount() - 1);
        run.setLastRolledSurfaceId(surfaceId > 0 ? surfaceId : (run.getDiceFaces().isEmpty() ? 2001 : run.getDiceFaces().get(0)));
        run.setDiceStatus(1);
        getPlayer().save();
        return run;
    }

    public ChessRogueProgress.ActiveRun confirmRoll() {
        var run = progress.getActiveRun();
        if (run == null || !run.isActive()) return null;
        run.setDiceStatus(2);
        run.setPassiveAccumulateValue(run.getPassiveAccumulateValue() + 1);
        // Apply compatible dice effect: +30 cosmic fragments (or +1 countdown if unstable)
        if (run.getCountdown() <= 2) {
            run.setCountdown(run.getCountdown() + 1);
        } else {
            run.setFragments(run.getFragments() + 30);
        }
        getPlayer().save();
        return run;
    }

    public List<GameItem> modifierSelectCell(int cellId) {
        var run = progress.getActiveRun();
        if (run != null && run.isActive()) {
            var cell = findCell(run, cellId);
            if (cell != null && cell.getBeaconType() == 0) {
                cell.setBeaconType(1); // Apply Enhanced beacon
            }
            run.setFragments(run.getFragments() + 20);
            getPlayer().save();
        }
        return List.of();
    }

    public ChessRogueProgress.ActiveRun enterNextLayer() {
        var run = progress.getActiveRun();
        if (run == null || !run.isActive()) return null;
        var area = ChessRogueGameData.get().areas().get(run.getAreaId());
        int maxLayers = (area != null && !area.layerIds().isEmpty()) ? area.layerIds().size() : 3;
        int nextIdx = run.getLayerIndex() + 1;
        if (nextIdx >= maxLayers) {
            // Already at final layer
            return run;
        }
        run.setLayerIndex(nextIdx);
        int nextLayerId = (area != null && nextIdx < area.layerIds().size())
                ? area.layerIds().get(nextIdx)
                : run.getAreaId() * 10 + (nextIdx + 1);

        // Spec §2.5: Elation 7pt gives +1 reroll on layer transition
        if (!run.isNous() && progress.getSwarmAeonPoints().getOrDefault(7, 0) >= 7) {
            run.setRerollCount(run.getRerollCount() + 1);
        }
        buildHoneycombLayer(run, nextLayerId, nextIdx);
        getPlayer().save();
        return run;
    }

    public void leaveRun() {
        // Keep activeRun intact for resume; return player to normal lineup
        if (getPlayer().getLineupManager() != null) {
            getPlayer().getLineupManager().setCurrentExtraLineup(0, false);
        }
        getPlayer().save();
    }

    public List<GameItem> settleRun(boolean isGiveUp) {
        var run = progress.getActiveRun();
        List<GameItem> rewards = new ArrayList<>();
        if (run == null) return rewards;

        var gd = ChessRogueGameData.get();
        var area = gd.areas().get(run.getAreaId());
        int maxLayers = (area != null && !area.layerIds().isEmpty()) ? area.layerIds().size() : 3;
        boolean cleared = !isGiveUp && run.isLayerBossDefeated() && run.getLayerIndex() >= maxLayers - 1;
        int diffNum = parseDifficultyNum(area != null ? area.difficulty() : "Difficulty_1");

        // Spec §3.1 Gold & Gears score table: I=5000, II=7000, III=10000, IV=12000, V=14000
        int baseScore = switch (diffNum) {
            case 1 -> 5000;
            case 2 -> 7000;
            case 3 -> 10000;
            case 4 -> 12000;
            default -> 14000;
        };
        int score = cleared ? baseScore : Math.max(500, run.getClearedCellsCount() * 250);
        int talentPts = cleared ? (250 + diffNum * 100) : Math.max(50, run.getClearedCellsCount() * 25);

        // Gold & Gears recognition-zone 2x drop bonus (Spec §3.4: I-II ±20, III ±30, IV-V ±40)
        int zoneLimit = diffNum <= 2 ? 20 : (diffNum == 3 ? 30 : 40);
        boolean inCognitionZone = run.isNous() && Math.abs(run.getCognitionValue()) <= zoneLimit;
        if (inCognitionZone) talentPts *= 2;

        if (run.isNous()) {
            progress.setNousTalentPoints(progress.getNousTalentPoints() + talentPts);
            if (cleared) {
                boolean firstClear = progress.getClearedNousAreaIds().add(run.getAreaId());
                if (run.getAreaId() >= 401 && run.getAreaId() < 405) {
                    progress.getUnlockedNousAreaIds().add(run.getAreaId() + 1);
                }
                if (run.getAreaId() == 405) {
                    // Unlock Conundrum levels & Erudition path
                    progress.getUnlockedNousConundrums().addAll(gd.nousConundrums().keySet());
                    progress.setEruditionPathUnlocked(true);
                }
                if (firstClear) {
                    grantFirstClearRewards(rewards);
                }
            }
        } else {
            // Swarm Disaster Trail of Pathstrider points & progression
            int curPts = progress.getSwarmAeonPoints().getOrDefault(run.getAeonId(), 0);
            progress.getSwarmAeonPoints().put(run.getAeonId(), curPts + (cleared ? 3 : 1));
            if (cleared) {
                boolean firstClear = progress.getClearedSwarmAreaIds().add(run.getAreaId());
                if (run.getAreaId() >= 203 && run.getAreaId() < 205) {
                    progress.getUnlockedSwarmAreaIds().add(run.getAreaId() + 1);
                }
                if (run.getAreaId() == 205) {
                    progress.setPropagationPathUnlocked(true);
                }
                if (firstClear) {
                    grantFirstClearRewards(rewards);
                }
            }
        }

        var settlement = new ChessRogueProgress.LastSettlement();
        settlement.setNous(run.isNous());
        settlement.setAreaId(run.getAreaId());
        settlement.setDifficulty(diffNum);
        settlement.setFinished(cleared);
        settlement.setScore(score);
        settlement.setTalentPointsEarned(talentPts);
        settlement.setClearedCells(run.getClearedCellsCount());
        progress.setLastSettlement(settlement);

        run.setActive(false);
        progress.setActiveRun(null);
        if (getPlayer().getLineupManager() != null) {
            getPlayer().getLineupManager().setCurrentExtraLineup(0, false);
        }
        getPlayer().save();
        return rewards;
    }

    private void grantFirstClearRewards(List<GameItem> out) {
        // Spec §2.1 & §3.1: First clear rewards Stellar Jade x120, Relic Remains x100, Credit x2000
        int[][] items = { {GameConstants.MATERIAL_HCOIN_ID, 120}, {235, 100}, {GameConstants.MATERIAL_COIN_ID, 2000} };
        for (int[] pair : items) {
            var excel = GameData.getItemExcelMap().get(pair[0]);
            if (excel != null) {
                var gi = new GameItem(excel, pair[1]);
                out.add(gi);
            }
        }
        if (!out.isEmpty() && getPlayer().getInventory() != null) getPlayer().getInventory().addItems(out);
    }

    public int enableNousTalent(int talentId) {
        var entry = ChessRogueGameData.get().nousTalents().get(talentId);
        if (entry == null) return 1;
        if (progress.getEnabledNousTalentIds().contains(talentId)) return 0;
        int cost = Math.max(0, entry.costNum());
        if (progress.getNousTalentPoints() < cost) return 1;
        progress.setNousTalentPoints(progress.getNousTalentPoints() - cost);
        progress.getEnabledNousTalentIds().add(talentId);
        getPlayer().save();
        return 0;
    }

    public List<Integer> editNousDice(int branchId, List<Integer> surfaces) {
        var gd = ChessRogueGameData.get();
        var branch = gd.nousDiceBranches().get(branchId);
        List<Integer> finalFaces;
        if (surfaces == null || surfaces.isEmpty()) {
            // Reset to default branch faces
            finalFaces = branch != null ? new ArrayList<>(branch.defaultSurfaces()) : new ArrayList<>();
        } else {
            finalFaces = new ArrayList<>(surfaces);
        }
        progress.getCustomDiceFaces().put(branchId, finalFaces);
        progress.getUnlockedNousDiceBranches().add(branchId);
        if (progress.getActiveRun() != null && progress.getActiveRun().isActive() && progress.getActiveRun().getDiceBranchId() == branchId) {
            progress.getActiveRun().setDiceFaces(new ArrayList<>(finalFaces));
        }
        getPlayer().save();
        return finalFaces;
    }

    public int selectSubStory(int subStoryId, int optionId) {
        if (progress.getActiveRun() != null) {
            progress.getActiveRun().setCurrentSubStoryId(subStoryId);
        }
        if (optionId > 0) {
            int cur = progress.getAeonTalkCounts().getOrDefault(optionId, 0);
            progress.getAeonTalkCounts().put(optionId, cur + 1);
        }
        getPlayer().save();
        return optionId;
    }

    public int finishSubStory(int subStoryId) {
        var run = progress.getActiveRun();
        boolean isNous = run != null && run.isNous();
        if (isNous) {
            progress.getFinishedNousSubStoryIds().add(subStoryId);
            progress.getNousMainStoryStatus().put(subStoryId, 2);
        } else {
            progress.getFinishedSwarmSubStoryIds().add(subStoryId);
            progress.getUnlockedSwarmStoryIds().add(subStoryId);
        }
        getPlayer().save();
        return subStoryId;
    }

    public List<GameItem> skipTeachingLevel() {
        List<GameItem> rewards = new ArrayList<>();
        if (!progress.isTeachingLevelSkipped()) {
            progress.setTeachingLevelSkipped(true);
            progress.getClearedSwarmAreaIds().addAll(List.of(101, 102));
            progress.getClearedNousAreaIds().addAll(List.of(301, 302));
            grantFirstClearRewards(rewards);
            getPlayer().save();
        }
        return rewards;
    }

    private static ChessRogueProgress.BoardCell findCell(ChessRogueProgress.ActiveRun run, int cellId) {
        for (var c : run.getCells()) {
            if (c.getId() == cellId) return c;
        }
        return null;
    }

    private static int parseDifficultyNum(String diff) {
        if (diff == null) return 1;
        int idx = diff.lastIndexOf('_');
        if (idx >= 0 && idx + 1 < diff.length()) {
            try { return Integer.parseInt(diff.substring(idx + 1)); } catch (NumberFormatException ignored) {}
        }
        return 1;
    }
}
