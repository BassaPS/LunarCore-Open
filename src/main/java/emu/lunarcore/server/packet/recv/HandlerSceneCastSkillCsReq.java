package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.avatar.GameAvatar;
import emu.lunarcore.game.battle.skills.MazeSkill;
import emu.lunarcore.game.challenge.peak.ChallengePeakInstance;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.scene.entity.EntityMonster;
import emu.lunarcore.LunarCore;
import emu.lunarcore.proto.SceneCastSkillCsReqOuterClass.SceneCastSkillCsReq;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.NativeSceneCast4752;
import emu.lunarcore.server.packet.send.PacketSceneCastSkillMpUpdateScNotify;
import emu.lunarcore.server.packet.send.PacketSceneCastSkillScRsp;
import it.unimi.dsi.fastutil.ints.IntLinkedOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;

@Opcodes(CmdId.SceneCastSkillCsReq)
public class HandlerSceneCastSkillCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = SceneCastSkillCsReq.parseFrom(data);

        // Setup variables
        Player player = session.getPlayer();
        MazeSkill skill = null;

        // Check if player casted a maze skill
        if (player.getScene().getAvatarEntityIds().contains(req.getCasterId())) {
            // Get casting avatar
            GameAvatar caster = player.getCurrentLeaderAvatar();

            // Sanity check, but should never happen
            if (caster == null) {
                session.send(new PacketSceneCastSkillScRsp(req.getAttackedGroupId()));
                return;
            }

            // Check if normal attack or technique was used
            if (req.getSkillIndex() > 0) {
                boolean alreadyPaid = player.consumeCostMpAlreadyPaid(req.getAttackedGroupId());
                if (!alreadyPaid && caster.getAvatarId() != 1308) {
                    player.getCurrentLineup().removeMp(1);
                    player.save();
                }
                session.send(new PacketSceneCastSkillMpUpdateScNotify(req.getAttackedGroupId(), player.getCurrentLineup().getMp()));
                // Cast skill effects
                if (caster.getExcel().getMazeSkill() != null) {
                    skill = caster.getExcel().getMazeSkill();
                    skill.onCast(caster, req.getTargetMotion());
                }
            } else {
                skill = caster.getExcel().getMazeAttack();
            }
        }

        IntSet assistMonsters = NativeSceneCast4752.readAssistTargets(data);
        for (var assistWave : req.getAssistMonsterWaveList()) {
            for (int id : assistWave.getEntityIdList()) {
                assistMonsters.add(id);
            }
        }
        // 4.7.52 normal hits may report only assist targets (#9 or nested #2).
        IntSet hitTargets = new IntLinkedOpenHashSet(assistMonsters);
        for (int id : req.getHitTargetEntityIdList()) hitTargets.add(id);

        LunarCore.getLogger().debug("Scene cast source={} cast={} skill={} targets={} assists={}",
                req.getCasterId(), req.getAttackedGroupId(), req.getSkillIndex(),
                hitTargets.size(), assistMonsters.size());

        // Giant ChallengePeak beta bosses (e.g. W5_Gluttony 5035010 / W6_Opal 8034020) can have offset
        // adventure colliders that miss melee raycasts; if the player swings normal attack within 12m,
        // engage the living arena monster cleanly instead of softlocking battle entry.
        if (hitTargets.isEmpty() && req.getSkillIndex() == 0
                && player.getScene() != null
                && player.getScene().getAvatarEntityIds().contains(req.getCasterId())
                && player.getInstance(ChallengePeakInstance.class) != null) {
            EntityMonster nearest = null;
            long bestDistSq = 12_000L * 12_000L;
            for (EntityMonster m : player.getScene().getEntities(EntityMonster.class)) {
                if (m == null || !m.isAlive()) continue;
                long d = player.getPos().getFast2dDist(m.getPos());
                if (d <= bestDistSq) {
                    bestDistSq = d;
                    nearest = m;
                }
            }
            if (nearest != null) {
                hitTargets.add(nearest.getEntityId());
                LunarCore.getLogger().info("[ChallengePeak] Proximity fallback engaged boss entity={} npc={} distSq={}",
                        nearest.getEntityId(), nearest.getExcel().getId(), bestDistSq);
            }
        }

        if (!hitTargets.isEmpty()) {

            // Start battle
            session.getServer().getBattleService().attack(player, req.getCasterId(), req.getAttackedGroupId(), skill, hitTargets, assistMonsters);
        } else {
            // We had no targets for some reason
            session.send(new PacketSceneCastSkillScRsp(req.getAttackedGroupId()));
        }
    }

}
