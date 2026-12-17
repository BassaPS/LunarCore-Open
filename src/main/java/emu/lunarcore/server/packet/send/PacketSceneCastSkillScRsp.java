package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.LunarCore;
import emu.lunarcore.proto.SceneCastSkillScRspOuterClass.SceneCastSkillScRsp;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeSceneCast4752;
import it.unimi.dsi.fastutil.ints.IntLinkedOpenHashSet;

public class PacketSceneCastSkillScRsp extends BasePacket {

    /**
     * Returns an error to the client
     */
    public PacketSceneCastSkillScRsp() {
        super(CmdId.SceneCastSkillScRsp);

        var data = SceneCastSkillScRsp.newInstance()
                .setRetcode(1);

        this.setData(data);
    }

    /**
     * No battle was started, but we still want to send the attacked group id to the client
     * @param attackedGroupId
     */
    public PacketSceneCastSkillScRsp(int attackedGroupId) {
        super(CmdId.SceneCastSkillScRsp);

        var data = SceneCastSkillScRsp.newInstance()
                .setAttackedGroupId(attackedGroupId);

        this.setData(data);
    }

    public PacketSceneCastSkillScRsp(Battle battle, int attackedGroupId) {
        super(CmdId.SceneCastSkillScRsp);

        // Build data
        var battleInfo = battle.toProto();
        var data = SceneCastSkillScRsp.newInstance()
                .setAttackedGroupId(attackedGroupId)
                .setBattleInfo(battleInfo);

        var monsters = new IntLinkedOpenHashSet();
        for (var monster : battle.getNpcMonsters()) {
            if (monster.getEntityId() != 0) monsters.add(monster.getEntityId());
        }
        this.setData(NativeSceneCast4752.withBattleMonsters(data.toByteArray(), monsters));
        LunarCore.getLogger().info("Scene battle reply cast={} battle={} stage={} avatars={} waves={} scene_monsters={}",
                attackedGroupId, battleInfo.getBattleId(), battleInfo.getStageId(),
                battleInfo.getBattleAvatarList().length(), battleInfo.getMonsterWaveList().length(), monsters.size());
    }
}
