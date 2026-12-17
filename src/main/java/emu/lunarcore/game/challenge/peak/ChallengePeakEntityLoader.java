package emu.lunarcore.game.challenge.peak;

import emu.lunarcore.GameConstants;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.config.GroupInfo;
import emu.lunarcore.data.config.MonsterInfo;
import emu.lunarcore.data.config.NpcInfo;
import emu.lunarcore.game.scene.Scene;
import emu.lunarcore.game.scene.SceneEntityLoader;
import emu.lunarcore.game.scene.entity.EntityMonster;
import emu.lunarcore.game.scene.entity.EntityNpc;

/** Stateless singleton. A fresh Peak Scene owns its own entities and per-attempt defeated list. */
public final class ChallengePeakEntityLoader extends SceneEntityLoader {
    public static final ChallengePeakEntityLoader INSTANCE = new ChallengePeakEntityLoader();
    private ChallengePeakEntityLoader() {}

    @Override public void onSceneLoad(Scene scene) {
        var instance = scene.getPlayer().getInstance(ChallengePeakInstance.class);
        if (instance == null) return;
        var arena = ChallengePeakGameData.arena(instance.getRun().levelId);
        if (arena == null) return;
        scene.setLeaveEntryId(GameConstants.CHALLENGE_PEAK_ENTRANCE);
        scene.loadGroup(arena.mazeGroupId());
        for (var group : scene.getFloorInfo().getGroups().values()) {
            if (group.getLoadSide() == GroupInfo.GroupLoadSide.Server && !group.getPropList().isEmpty() && group.getMonsterList().isEmpty()) scene.loadGroup(group);
        }
    }

    @Override public EntityMonster loadMonster(Scene scene, GroupInfo group, MonsterInfo info) {
        var instance = scene.getPlayer().getInstance(ChallengePeakInstance.class);
        if (instance == null || !instance.getRun().active || instance.getRun().status != 1) return null;
        var arena = ChallengePeakGameData.arena(instance.getRun().levelId);
        if (arena == null || group.getId() != arena.mazeGroupId() || instance.getRun().defeatedMonsters.contains(info.ID)) return null;
        int index = info.ID - 200001;
        int[] stages = instance.stages();
        if (index < 0 || index >= stages.length) return null;
        var npc = GameData.getNpcMonsterExcelMap().get(ChallengePeakGameData.npcFor(stages[index], arena));
        if (npc == null) return null;
        var monster = new EntityMonster(scene, npc, group, info);
        monster.setEventId(stages[index]); monster.setCustomStage(stages[index]);
        return monster;
    }

    @Override public EntityNpc loadNpc(Scene scene, GroupInfo group, NpcInfo info) { return null; }
}
