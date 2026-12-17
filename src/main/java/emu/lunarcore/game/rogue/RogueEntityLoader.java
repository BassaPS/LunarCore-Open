package emu.lunarcore.game.rogue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import emu.lunarcore.GameConstants;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.config.GroupInfo;
import emu.lunarcore.data.config.MonsterInfo;
import emu.lunarcore.data.config.NpcInfo;
import emu.lunarcore.data.config.PropInfo;
import emu.lunarcore.game.enums.PropState;
import emu.lunarcore.game.enums.PropType;
import emu.lunarcore.game.scene.Scene;
import emu.lunarcore.game.scene.SceneEntityLoader;
import emu.lunarcore.game.scene.entity.EntityMonster;
import emu.lunarcore.game.scene.entity.EntityNpc;
import emu.lunarcore.game.scene.entity.EntityProp;
import emu.lunarcore.proto.SceneEntityInfoOuterClass.SceneEntityInfo;

public final class RogueEntityLoader extends SceneEntityLoader {
    public static final RogueEntityLoader INSTANCE = new RogueEntityLoader();
    private RogueEntityLoader() {}
    private RogueInstance instance(Scene scene) { return scene.getPlayer().getInstance(RogueInstance.class); }
    private boolean belongs(RogueInstance instance, GroupInfo group) {
        var room = instance == null ? null : instance.roomData();
        return room != null && (room.GroupID == group.getId() || room.GroupWithContent.containsKey(group.getId()));
    }
    @Override public void onSceneLoad(Scene scene) {
        var instance = instance(scene); if (instance == null || instance.roomData() == null) return;
        var room = instance.roomData(); scene.setLeaveEntryId(GameConstants.ROGUE_ENTRANCE);
        List<Integer> groups = new ArrayList<>(); groups.add(room.GroupID);
        for (int group : room.GroupWithContent.keySet()) if (!groups.contains(group)) groups.add(group);
        groups.sort(Integer::compareTo); for (int group : groups) scene.loadGroup(group);
    }
    @Override public EntityMonster loadMonster(Scene scene, GroupInfo group, MonsterInfo info) {
        var instance = instance(scene);
        if (!belongs(instance, group) || info.isIsDelete() || info.isIsClientOnly() || instance.getRun().status != 1) return null;
        var current = instance.getRun().currentRoom();
        long identity = ((long)group.getId() << 32) | Integer.toUnsignedLong(info.getID());
        if (current == null || current.defeated.contains(identity)) return null;
        var selected = current.monsters.stream().filter(spawn -> spawn.groupId == group.getId() && spawn.instId == info.getID()).findFirst().orElse(null);
        if (selected == null) return null;
        int monsterId = selected.monsterId;
        var row = RogueGameData.monster(monsterId);
        var npc = row == null ? null : GameData.getNpcMonsterExcelMap().get(row.NpcMonsterID);
        if (npc == null || !GameData.getStageExcelMap().containsKey(row.EventID)) return null;
        EntityMonster monster = new EntityMonster(scene, npc, group, info) {
            @Override public SceneEntityInfo toSceneEntityProto() {
                var entity = super.toSceneEntityProto();
                entity.getMutableNpcMonster().getMutableExtraInfo().getMutableRogueGameInfo().setRogueMonsterId(monsterId).setLevel(getCustomLevel());
                return entity;
            }
        };
        monster.setEventId(row.EventID); monster.setCustomStage(row.EventID); monster.setCustomLevel(instance.monsterLevel()); monster.setWorldLevel(scene.getPlayer().getWorldLevel());
        return monster;
    }
    @Override public EntityProp loadProp(Scene scene, GroupInfo group, PropInfo info) {
        var instance = instance(scene);
        if (!belongs(instance, group) || info.isIsDelete() || info.isIsClientOnly() || !info.isLoadOnInitial()) return null;
        var excel = GameData.getPropExcelMap().get(info.getPropID());
        if (excel == null || excel.isDisabled()) return null;
        var room = instance.getRun().currentRoom();
        if (excel.getPropType() == PropType.PROP_ROGUE_DOOR && group.getId() == instance.roomData().GroupID) {
            // Deterministic pinned M7H reference policy; multi-door ordering is not official-capture verified.
            List<PropInfo> portals = group.getPropList().stream().filter(prop -> !prop.isIsDelete() && GameData.getPropExcelMap().get(prop.getPropID()) != null
                    && GameData.getPropExcelMap().get(prop.getPropID()).getPropType() == PropType.PROP_ROGUE_DOOR).sorted(Comparator.comparingInt(PropInfo::getID)).toList();
            List<Integer> targets = room.nextSites.stream().sorted().toList();
            int index = portals.indexOf(info);
            var next = index < 0 || targets.isEmpty() ? null : instance.getRun().room(targets.get(Math.min(index, targets.size() - 1)));
            // Current1000 is an exit. Use the pinned upstream room-type policy with verified current portal rows.
            int portalId = 1000;
            if (next != null) {
                var destination = RogueGameData.room(next.roomId);
                if (destination == null) return null;
                portalId = switch (destination.RogueRoomType) { case 3, 8 -> 1022; case 5 -> 1023; default -> 1021; };
            }
            var portalExcel = GameData.getPropExcelMap().get(portalId);
            if (portalExcel == null || portalExcel.isDisabled() || portalExcel.getPropType() != PropType.PROP_ROGUE_DOOR) return null;
            var prop = new RogueEntityProp(scene, portalExcel, group, info, next == null ? 0 : next.roomId, next == null ? 0 : next.siteId);
            prop.setState((room.cleared || room.skipped) && !instance.getRun().pending() ? PropState.Open : PropState.Closed, false); return prop;
        }
        // Do not inherit the ordinary-world loader's force-open-door overrides or persist earlier runs' state.
        EntityProp prop = new EntityProp(scene, excel, group, info); prop.setState(info.getState(), false);
        RogueImmersionService.prepare(prop); return prop;
    }
    @Override public EntityNpc loadNpc(Scene scene, GroupInfo group, NpcInfo info) {
        if(!belongs(instance(scene),group)||info.isIsDelete()||info.isIsClientOnly()||!info.isLoadOnInitial())return null;
        var existing=instance(scene).getRun().currentRoom().dialogue;
        if(info.getNPCID()==3013&&RogueDialogueService.isClosed(existing)&&existing.groupId==group.getId()&&existing.instId==info.getID())return null;
        return new EntityNpc(scene,group,info){
            @Override public SceneEntityInfo toSceneEntityProto(){
                var entity=super.toSceneEntityProto();var state=RogueDialogueService.npc(scene.getPlayer(),scene,group,info);
                if(state!=null&&!state.closed)entity.getMutableNpc().getMutableExtraInfo().getMutableRogueGameInfo().setAIAFEKGBFIF(state.handle).setMJBKNMJHOGP(state.progress).setOEANPIHCHHF(state.npcConfigId);
                return entity;
            }
        };
    }
}
