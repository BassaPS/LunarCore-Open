package emu.lunarcore.game.rogue.tourn;

import java.io.IOException;
import java.util.List;
import emu.lunarcore.data.excel.MazePlaneExcel;
import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.battle.MazeBuff;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.player.PlayerGameInstance;
import emu.lunarcore.game.scene.Scene;
import emu.lunarcore.game.scene.SceneEntityLoader;
import emu.lunarcore.game.scene.entity.EntityMonster;
import emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus;
import emu.lunarcore.proto.BattleStatisticsOuterClass.BattleStatistics;

public final class RogueTournInstance extends PlayerGameInstance {
    private final RogueTournManager manager;
    private final RogueTournProgress.Run run;
    public RogueTournInstance(Player player,RogueTournManager manager,RogueTournProgress.Run run){setPlayer(player);this.manager=manager;this.run=run;}
    public RogueTournProgress.Run getRun(){return run;}
    private boolean owns(int plane,int floor){var r=run.room();return run.inScene&&r!=null&&r.planeId==plane&&r.floorId==floor;}
    @Override public SceneEntityLoader getSceneEntityLoader(MazePlaneExcel plane,int floor){return owns(plane.getId(),floor)?new RogueTournEntityLoader(run.room()):null;}
    @Override public int getSceneGameMode(Scene scene){return owns(scene.getPlaneId(),scene.getFloorId())?17:super.getSceneGameMode(scene);}
    @Override public int getScenePositionVersion(Scene scene){return owns(scene.getPlaneId(),scene.getFloorId())?run.sceneVersion:super.getScenePositionVersion(scene);}
    @Override public boolean allowOrdinaryBattleDrops(Battle battle){return !owns(getPlayer().getPlaneId(),getPlayer().getFloorId());}
    @Override public boolean allowBattleDefeatTeleport(Battle battle){return !owns(getPlayer().getPlaneId(),getPlayer().getFloorId());}
    @Override public void onBattleStart(Battle battle){if(!owns(getPlayer().getPlaneId(),getPlayer().getFloorId()))return;for(var b:run.buffs)battle.addBuff(new MazeBuff(b.id,b.level,-1,-1));manager.applyFormulaBattleBuffs(battle);}
    @Override public void onBattleFinish(Battle battle,BattleEndStatus status,BattleStatistics stats){manager.onBattleFinish(battle,status);}
    @Override public void onAdventureMonstersDefeated(List<EntityMonster> monsters){
        synchronized(getPlayer()){
            if(getPlayer().getInstance()==this&&manager.getProgress().run==run&&!getPlayer().isInBattle())manager.onAdventureMonstersDefeated(monsters);
        }
    }
    @Override public byte[] handleRogueCommonPending(byte[] data)throws IOException{return manager.handleCommon(data);}
    @Override public void onLeave(){manager.onInstanceLeave(run);}
}
