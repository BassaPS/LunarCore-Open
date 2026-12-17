package emu.lunarcore.game.challenge.tierce;

import emu.lunarcore.data.GameData;
import emu.lunarcore.data.config.GroupInfo;
import emu.lunarcore.data.config.MonsterInfo;
import emu.lunarcore.data.config.NpcInfo;
import emu.lunarcore.game.scene.Scene;
import emu.lunarcore.game.scene.SceneEntityLoader;
import emu.lunarcore.game.scene.entity.EntityMonster;
import emu.lunarcore.game.scene.entity.EntityNpc;

public final class ChallengeTierceEntityLoader extends SceneEntityLoader {
    public static final ChallengeTierceEntityLoader INSTANCE = new ChallengeTierceEntityLoader();
    private ChallengeTierceEntityLoader() {}
    private ChallengeTierceInstance instance(Scene scene) { return scene.getPlayer().getInstance(ChallengeTierceInstance.class); }
    @Override public void onSceneLoad(Scene scene) {
        var instance = instance(scene); if (instance == null || !instance.owns(scene)) return;
        scene.setLeaveEntryId(instance.plan().lobby());
        scene.loadGroup(instance.node().group());
        for (var group : scene.getFloorInfo().getGroups().values())
            if (group.getLoadSide() == GroupInfo.GroupLoadSide.Server && !group.getPropList().isEmpty() && group.getMonsterList().isEmpty()) scene.loadGroup(group);
    }
    @Override public EntityMonster loadMonster(Scene scene, GroupInfo group, MonsterInfo info) {
        var instance = instance(scene);
        if (instance == null || !instance.owns(scene) || instance.run().stageComplete || instance.node().group() != group.getId()
                || info.isIsDelete() || info.isIsClientOnly()) return null;
        long key = ((long) group.getId() << 32) | Integer.toUnsignedLong(info.getID());
        if (instance.run().defeated.contains(key)) return null;
        var monster = instance.node().monsters().get(info.getID()); if (monster == null) return null;
        var excel = GameData.getNpcMonsterExcelMap().get(monster.getNpcMonsterId()); if (excel == null) return null;
        var entity = new EntityMonster(scene, excel, group, info);
        entity.setEventId(monster.getEventId()); entity.setCustomStage(monster.getEventId());
        return entity;
    }
    @Override public EntityNpc loadNpc(Scene scene, GroupInfo group, NpcInfo info) { return null; }
}
