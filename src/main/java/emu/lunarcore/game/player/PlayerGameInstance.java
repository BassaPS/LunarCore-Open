package emu.lunarcore.game.player;

import java.io.IOException;
import java.util.List;

import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.data.excel.MazePlaneExcel;
import emu.lunarcore.game.scene.Scene;
import emu.lunarcore.game.scene.SceneEntityLoader;
import emu.lunarcore.game.scene.entity.EntityMonster;
import emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus;
import emu.lunarcore.proto.BattleStatisticsOuterClass.BattleStatistics;
import lombok.Getter;

@Getter
public abstract class PlayerGameInstance {
    private transient Player player;
    
    public void setPlayer(Player player) {
        if (this.player == null) {
            this.player = player;
        }
    }

    /** Return a loader only for a scene belonging to this active run. */
    public SceneEntityLoader getSceneEntityLoader(MazePlaneExcel plane, int floorId) {
        return null;
    }

    /** Modes with their own verified reward flow can suppress ordinary world drops. */
    public boolean allowOrdinaryBattleDrops(Battle battle) {
        return true;
    }

    /** Board-mode combat state belongs to its run, rather than the owned maze party. */
    public boolean allowOwnedAvatarBattleUpdates(Battle battle) {
        return true;
    }

    public boolean allowBattleDefeatTeleport(Battle battle) {
        return true;
    }

    public int getSceneGameMode(Scene scene) {
        return scene.getPlaneType().getVal();
    }

    public int getScenePositionVersion(Scene scene) {
        return 1;
    }

    /** Shared Rogue/DU opcode; null means this active instance does not handle it. */
    public byte[] handleRogueCommonPending(byte[] request) throws IOException {
        return null;
    }
    
    // Events

    /** A technique defeated every targeted monster without entering a battle. Scene cleanup never calls this. */
    public void onAdventureMonstersDefeated(List<EntityMonster> monsters) {
    }
    
    /**
     * Called when the player starts a battle while in the instance
     * @param battle
     */
    public abstract void onBattleStart(Battle battle);
    
    /**
     * Called when the player finishes a battle while in the instance
     * @param battle
     * @param result
     * @param stats
     */
    public abstract void onBattleFinish(Battle battle, BattleEndStatus result, BattleStatistics stats);
    
    /**
     * Called when the player leaves the instance
     */
    public abstract void onLeave();
}
