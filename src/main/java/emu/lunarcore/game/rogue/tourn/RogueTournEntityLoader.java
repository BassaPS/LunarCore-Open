package emu.lunarcore.game.rogue.tourn;

import java.util.*;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.config.*;
import emu.lunarcore.game.enums.PropState;
import emu.lunarcore.game.enums.PropType;
import emu.lunarcore.game.scene.Scene;
import emu.lunarcore.game.scene.SceneEntityLoader;
import emu.lunarcore.game.scene.entity.*;
import emu.lunarcore.proto.SceneEntityInfoOuterClass.SceneEntityInfo;
import emu.lunarcore.proto.NpcMonsterRogueInfoOuterClass.NpcMonsterRogueInfo;
import emu.lunarcore.server.packet.send.PacketSceneGroupRefreshScNotify;

/** DU keeps one scene per floor and scopes entities to the run's current room. */
public final class RogueTournEntityLoader extends SceneEntityLoader {
    private RogueTournProgress.Room room;
    public RogueTournEntityLoader(RogueTournProgress.Room room){this.room=room;}
    @Override public void onSceneLoad(Scene scene){for(int id:room.groups)scene.loadGroup(id);}
    @Override public EntityMonster loadMonster(Scene scene,GroupInfo group,MonsterInfo source) {
        var slot=room.monsters.stream().filter(m->m.groupId==group.getId()&&m.configId==source.getID()).findFirst().orElse(null);
        if(slot==null||room.defeated.contains(slot.configId))return null;
        var excel=GameData.getNpcMonsterExcelMap().get(slot.npcId);if(excel==null)return null;
        return new TournMonster(scene,excel,group,source,slot);
    }
    @Override public EntityProp loadProp(Scene scene,GroupInfo group,PropInfo source) {
        if(!room.groups.contains(group.getId())||source.getPropID()==1063)return null;
        // Combat circuit never populates reward chests/shops with unmodeled free interactions.
        if(group.getGroupName().contains("Content_"))return null;
        var prop=super.loadProp(scene,group,source);
        if(prop!=null&&prop.getPropType()==PropType.PROP_ROGUE_DOOR)prop.setState(room.status==3?PropState.CustomState04:PropState.CustomState01,false);
        return prop;
    }
    @Override public EntityNpc loadNpc(Scene scene,GroupInfo group,NpcInfo source){return null;}

    public void swap(Scene scene,RogueTournProgress.Room next) {
        synchronized(scene) {
            var old=room;room=next;
            Set<Integer> reload=new HashSet<>();
            for(int id:old.groups){var group=scene.getFloorInfo().getGroups().get(id);if(group!=null&&group.getGroupName().contains("RogueModule_Tournament"))reload.add(id);}
            for(var entity:new ArrayList<>(scene.getEntities().values()))if(entity.getGroupId()!=0&&(reload.contains(entity.getGroupId())||!next.groups.contains(entity.getGroupId()))) {
                // A room transfer is not a prop destruction: do not run onRemove's healing/MP rewards.
                scene.getEntities().remove(entity.getEntityId());scene.getPlayer().sendPacket(new PacketSceneGroupRefreshScNotify(scene,null,entity));entity.setEntityId(0);
            }
            scene.getGroups().keySet().removeIf(id->reload.contains(id)||!next.groups.contains(id));
            scene.getHealingSprings().removeIf(p->reload.contains(p.getGroupId())||!next.groups.contains(p.getGroupId()));
            for(int id:next.groups)if(!scene.getGroups().containsKey(id))scene.loadGroup(id);
        }
    }
    public static void openDoors(Scene scene){for(var prop:scene.getEntities(EntityProp.class))if(prop.getPropType()==PropType.PROP_ROGUE_DOOR)prop.setState(PropState.CustomState04);}

    private static final class TournMonster extends EntityMonster {
        private final RogueTournProgress.Monster slot;
        TournMonster(Scene scene,emu.lunarcore.data.excel.NpcMonsterExcel excel,GroupInfo group,MonsterInfo source,RogueTournProgress.Monster slot){super(scene,excel,group,source);this.slot=slot;setEventId(slot.stageId);setCustomStage(slot.stageId);setCustomLevel(slot.level);setWorldLevel(scene.getPlayer().getWorldLevel());}
        @Override public SceneEntityInfo toSceneEntityProto(){var info=super.toSceneEntityProto();info.getMutableNpcMonster().getMutableExtraInfo().getMutableRogueGameInfo().setRogueMonsterId(slot.rogueMonsterId).setLevel(slot.level).setHardLevelGroup(1).setRogueMonsterKind(NpcMonsterRogueInfo.Kind.KIND_1);return info;}
    }
}
