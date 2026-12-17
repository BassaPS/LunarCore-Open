package emu.lunarcore.server.packet.recv.memoir;

import java.util.List;

import emu.lunarcore.game.memoir.NativeMemoir4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

/** Packet handlers for Heliobus (狐斎志異, Panel 50006). */
public final class HeliobusHandlers {
    private HeliobusHandlers() {}

    @Opcodes(NativeMemoir4752.CMD_HELIOBUS_ACTIVITY_DATA_CS_REQ)
    public static class ActivityData extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) {
            var st = session.getPlayer().getMemoirManager().getHeliobusState();
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_HELIOBUS_ACTIVITY_DATA_SC_RSP,
                    NativeMemoir4752.encodeHeliobusDataRsp(0, st)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_HELIOBUS_SNS_READ_CS_REQ)
    public static class SnsRead extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            int postId = NativeMemoir4752.parseSingleUInt32(data, 1);
            boolean ok = session.getPlayer().getMemoirManager().readHeliobusPost(postId);
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_HELIOBUS_SNS_READ_SC_RSP,
                    NativeMemoir4752.encodeHeliobusSnsReadRsp(ok ? 0 : 1, postId)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_HELIOBUS_SNS_POST_CS_REQ)
    public static class SnsPost extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            var req = NativeMemoir4752.parseHeliobusPostReq(data);
            var mgr = session.getPlayer().getMemoirManager();
            var post = mgr.publishHeliobusPost(req.postId(), req.titleId(), req.contentId());
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_HELIOBUS_SNS_POST_SC_RSP,
                    NativeMemoir4752.encodeHeliobusSnsPostRsp(post == null ? 1 : 0, post)));
            if (post != null) {
                session.send(NativeMemoir4752.packet(
                        NativeMemoir4752.CMD_HELIOBUS_INFO_CHANGED_NOTIFY,
                        NativeMemoir4752.encodeHeliobusInfoChangedNotify(mgr.getHeliobusState(), List.of(post))));
            }
        }
    }

    @Opcodes(NativeMemoir4752.CMD_HELIOBUS_SNS_LIKE_CS_REQ)
    public static class SnsLike extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            int postId = NativeMemoir4752.parseSingleUInt32(data, 7);
            boolean liked = session.getPlayer().getMemoirManager().toggleHeliobusLike(postId);
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_HELIOBUS_SNS_LIKE_SC_RSP,
                    NativeMemoir4752.encodeHeliobusSnsLikeRsp(postId > 0 ? 0 : 1, postId, liked)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_HELIOBUS_SNS_COMMENT_CS_REQ)
    public static class SnsComment extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            var req = NativeMemoir4752.parseHeliobusCommentReq(data);
            var post = session.getPlayer().getMemoirManager().commentHeliobusPost(req.postId(), req.commentId());
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_HELIOBUS_SNS_COMMENT_SC_RSP,
                    NativeMemoir4752.encodeHeliobusSnsCommentRsp(post == null ? 1 : 0, post)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_HELIOBUS_UPGRADE_LEVEL_CS_REQ)
    public static class UpgradeLevel extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) {
            int newLv = session.getPlayer().getMemoirManager().upgradeHeliobusLevel();
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_HELIOBUS_UPGRADE_LEVEL_SC_RSP,
                    NativeMemoir4752.encodeHeliobusUpgradeLevelRsp(newLv > 0 ? 0 : 1, Math.max(0, newLv))));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_HELIOBUS_SELECT_SKILL_CS_REQ)
    public static class SelectSkill extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            int skillId = NativeMemoir4752.parseSingleUInt32(data, 11);
            boolean ok = session.getPlayer().getMemoirManager().selectHeliobusSkill(skillId);
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_HELIOBUS_SELECT_SKILL_SC_RSP,
                    NativeMemoir4752.encodeHeliobusSelectSkillRsp(ok ? 0 : 1, skillId)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_HELIOBUS_ENTER_BATTLE_CS_REQ)
    public static class EnterBattle extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            var req = NativeMemoir4752.parseHeliobusEnterBattleReq(data);
            var battle = session.getPlayer().getMemoirManager().startHeliobusBattle(
                    req.eventId(), req.skillId(), req.avatarIds());
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_HELIOBUS_ENTER_BATTLE_SC_RSP,
                    NativeMemoir4752.encodeHeliobusEnterBattleRsp(battle == null ? 1 : 0, req.eventId(), battle)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_HELIOBUS_START_RAID_CS_REQ)
    public static class StartRaid extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            var req = NativeMemoir4752.parseHeliobusStartRaidReq(data);
            if (req.skillId() > 0) {
                session.getPlayer().getMemoirManager().selectHeliobusSkill(req.skillId());
            }
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_HELIOBUS_START_RAID_SC_RSP,
                    NativeMemoir4752.encodeHeliobusStartRaidRsp(
                            0, req.challengeId() > 0 ? req.challengeId() : req.raidId(),
                            session.getPlayer().getWorldLevel())));
        }
    }
}
