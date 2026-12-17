package emu.lunarcore.server.packet.recv.memoir;

import emu.lunarcore.game.memoir.NativeMemoir4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

/** Packet handlers for Aetherium Wars / AetherDivide (エーテル戦線, Panel 50005). */
public final class AetherDivideHandlers {
    private AetherDivideHandlers() {}

    @Opcodes(NativeMemoir4752.CMD_GET_AETHER_INFO_CS_REQ)
    public static class GetAetherInfo extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) {
            var st = session.getPlayer().getMemoirManager().getAetherDivideState();
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_GET_AETHER_INFO_SC_RSP,
                    NativeMemoir4752.encodeGetAetherInfoRsp(0, st)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_GET_AETHER_CHALLENGE_INFO_CS_REQ)
    public static class GetChallengeInfo extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) {
            var st = session.getPlayer().getMemoirManager().getAetherDivideState();
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_GET_AETHER_CHALLENGE_INFO_SC_RSP,
                    NativeMemoir4752.encodeGetAetherChallengeInfoRsp(0, st)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_ENTER_AETHER_SCENE_CS_REQ)
    public static class EnterScene extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) {
            session.getPlayer().getMemoirManager().ensureInitialData();
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_ENTER_AETHER_SCENE_SC_RSP,
                    NativeMemoir4752.encodeEnterAetherSceneRsp(0)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_LEAVE_AETHER_SCENE_CS_REQ)
    public static class LeaveScene extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) {
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_LEAVE_AETHER_SCENE_SC_RSP,
                    NativeMemoir4752.encodeLeaveAetherSceneRsp(0)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_SET_AETHER_LINEUP_CS_REQ)
    public static class SetLineup extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            var req = NativeMemoir4752.parseSetAetherLineupReq(data);
            var clean = session.getPlayer().getMemoirManager().setAetherLineup(req.slot(), req.spiritIds());
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_SET_AETHER_LINEUP_SC_RSP,
                    NativeMemoir4752.encodeSetAetherLineupRsp(0, req.slot(), clean)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_SWITCH_AETHER_LINEUP_SLOT_CS_REQ)
    public static class SwitchLineupSlot extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            int slot = NativeMemoir4752.parseSingleUInt32(data, 5);
            int cur = session.getPlayer().getMemoirManager().switchAetherLineupSlot(slot);
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_SWITCH_AETHER_LINEUP_SLOT_SC_RSP,
                    NativeMemoir4752.encodeSwitchAetherLineupSlotRsp(0, cur)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_AETHER_SPIRIT_EXP_UP_CS_REQ)
    public static class SpiritExpUp extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            var req = NativeMemoir4752.parseAetherExpUpReq(data);
            var sp = session.getPlayer().getMemoirManager()
                    .levelUpAetherSpirit(req.spiritId(), req.expItemCount() + req.extraCount());
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_AETHER_SPIRIT_EXP_UP_SC_RSP,
                    NativeMemoir4752.encodeAetherSpiritExpUpRsp(sp == null ? 1 : 0, sp)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_EQUIP_AETHER_PASSIVE_CS_REQ)
    public static class EquipPassiveSkill extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            var req = NativeMemoir4752.parseEquipAetherPassiveReq(data);
            var res = session.getPlayer().getMemoirManager()
                    .equipAetherPassive(req.spiritId(), req.itemId(), req.slot());
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_EQUIP_AETHER_PASSIVE_SC_RSP,
                    NativeMemoir4752.encodeEquipAetherPassiveRsp(
                            res.retcode(), res.spirit(), res.itemId(), res.num(), res.used())));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_CLEAR_AETHER_PASSIVE_CS_REQ)
    public static class ClearPassiveSkill extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            var req = NativeMemoir4752.parseClearAetherPassiveReq(data);
            var res = session.getPlayer().getMemoirManager()
                    .clearAetherPassive(req.spiritId(), req.slot());
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_CLEAR_AETHER_PASSIVE_SC_RSP,
                    NativeMemoir4752.encodeClearAetherPassiveRsp(
                            res.retcode(), res.spirit(), res.itemId(), res.num(), res.used())));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_AETHER_TAKE_CHALLENGE_REWARD_CS_REQ)
    public static class TakeChallengeReward extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            int cid = NativeMemoir4752.parseSingleUInt32(data, 11);
            var res = session.getPlayer().getMemoirManager().takeAetherChallengeReward(cid);
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_AETHER_TAKE_CHALLENGE_REWARD_SC_RSP,
                    NativeMemoir4752.encodeAetherTakeChallengeRewardRsp(res.retcode(), cid, res.rewards())));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_AETHER_REFRESH_ENDLESS_CS_REQ)
    public static class RefreshEndless extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) {
            int idx = session.getPlayer().getMemoirManager().refreshAetherEndless();
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_AETHER_REFRESH_ENDLESS_SC_RSP,
                    NativeMemoir4752.encodeAetherRefreshEndlessRsp(0, idx)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_START_AETHER_STAGE_BATTLE_CS_REQ)
    public static class StartStageBattle extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            int eventId = NativeMemoir4752.parseSingleUInt32(data, 1);
            var prep = session.getPlayer().getMemoirManager().prepareAetherBattle(eventId, -1);
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_START_AETHER_STAGE_BATTLE_SC_RSP,
                    NativeMemoir4752.encodeStartAetherStageBattleRsp(
                            0, prep.battleId(), prep.stageId(), prep.seed(), prep.team())));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_START_AETHER_CHALLENGE_BATTLE_CS_REQ)
    public static class StartChallengeBattle extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            var req = NativeMemoir4752.parseStartAetherChallengeReq(data);
            var prep = session.getPlayer().getMemoirManager().prepareAetherBattle(req.challengeId(), req.lineupSlot());
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_START_AETHER_CHALLENGE_BATTLE_SC_RSP,
                    NativeMemoir4752.encodeStartAetherChallengeBattleRsp(
                            0, prep.battleId(), prep.stageId(), prep.seed(), prep.team())));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_START_AETHER_SCENE_BATTLE_CS_REQ)
    public static class StartSceneBattle extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            var req = NativeMemoir4752.parseStartAetherSceneBattleReq(data);
            var prep = session.getPlayer().getMemoirManager().prepareAetherBattle(req.eventId(), -1);
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_START_AETHER_SCENE_BATTLE_SC_RSP,
                    NativeMemoir4752.encodeStartAetherSceneBattleRsp(
                            0, req.castEntityId2() > 0 ? req.castEntityId2() : req.castEntityId(),
                            prep.battleId(), prep.stageId(), prep.seed(), prep.team())));
        }
    }
}
