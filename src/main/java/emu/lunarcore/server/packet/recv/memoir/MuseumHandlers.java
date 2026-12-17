package emu.lunarcore.server.packet.recv.memoir;

import emu.lunarcore.game.memoir.NativeMemoir4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

/** Packet handlers for Belobog History and Culture Museum (ベロブルグ歴史文化博物館, Panel 50002). */
public final class MuseumHandlers {
    private MuseumHandlers() {}

    @Opcodes(NativeMemoir4752.CMD_GET_MUSEUM_INFO_CS_REQ)
    public static class GetMuseumInfo extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) {
            var st = session.getPlayer().getMemoirManager().getMuseumState();
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_GET_MUSEUM_INFO_SC_RSP,
                    NativeMemoir4752.encodeGetMuseumInfoRsp(0, st)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_BUY_NPC_STUFF_CS_REQ)
    public static class BuyNpcStuff extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            int staffId = NativeMemoir4752.parseSingleUInt32(data, 11);
            var mgr = session.getPlayer().getMemoirManager();
            int ret = mgr.buyMuseumStaff(staffId);
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_BUY_NPC_STUFF_SC_RSP,
                    NativeMemoir4752.encodeBuyNpcStuffRsp(ret, staffId)));
            if (ret == 0) {
                session.send(NativeMemoir4752.packet(
                        NativeMemoir4752.CMD_SYNC_MUSEUM_FUNDS_CHANGED_NOTIFY,
                        NativeMemoir4752.encodeSyncMuseumFundsNotify(mgr.getMuseumState().funds)));
            }
        }
    }

    @Opcodes(NativeMemoir4752.CMD_SET_STUFF_TO_AREA_CS_REQ)
    public static class SetStuffToArea extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            var req = NativeMemoir4752.parseSetStuffReq(data);
            int ret = session.getPlayer().getMemoirManager()
                    .setMuseumStaffToArea(req.areaId(), req.staffId(), req.pos());
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_SET_STUFF_TO_AREA_SC_RSP,
                    NativeMemoir4752.encodeSetStuffToAreaRsp(ret, req.pos(), req.areaId(), req.staffId())));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_REMOVE_STUFF_FROM_AREA_CS_REQ)
    public static class RemoveStuffFromArea extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            int staffId = NativeMemoir4752.parseSingleUInt32(data, 11);
            int ret = session.getPlayer().getMemoirManager().removeMuseumStaffFromArea(staffId);
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_REMOVE_STUFF_FROM_AREA_SC_RSP,
                    NativeMemoir4752.encodeRemoveStuffRsp(ret, staffId)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_UPGRADE_AREA_CS_REQ)
    public static class UpgradeArea extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            var req = NativeMemoir4752.parseUpgradeAreaReq(data);
            var mgr = session.getPlayer().getMemoirManager();
            int newLv = mgr.upgradeMuseumArea(req.areaId(), req.level());
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_UPGRADE_AREA_SC_RSP,
                    NativeMemoir4752.encodeUpgradeAreaRsp(newLv > 0 ? 0 : 1, req.areaId(), Math.max(0, newLv))));
            if (newLv > 0) {
                session.send(NativeMemoir4752.packet(
                        NativeMemoir4752.CMD_SYNC_MUSEUM_FUNDS_CHANGED_NOTIFY,
                        NativeMemoir4752.encodeSyncMuseumFundsNotify(mgr.getMuseumState().funds)));
            }
        }
    }

    @Opcodes(NativeMemoir4752.CMD_UPGRADE_AREA_STAT_CS_REQ)
    public static class UpgradeAreaStat extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            var req = NativeMemoir4752.parseUpgradeAreaStatReq(data);
            var mgr = session.getPlayer().getMemoirManager();
            int newLv = mgr.upgradeMuseumAreaStat(req.areaId(), req.statType(), req.level());
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_UPGRADE_AREA_STAT_SC_RSP,
                    NativeMemoir4752.encodeUpgradeAreaStatRsp(
                            newLv > 0 ? 0 : 1, req.statType(), Math.max(0, newLv), req.areaId())));
            if (newLv > 0) {
                session.send(NativeMemoir4752.packet(
                        NativeMemoir4752.CMD_SYNC_MUSEUM_FUNDS_CHANGED_NOTIFY,
                        NativeMemoir4752.encodeSyncMuseumFundsNotify(mgr.getMuseumState().funds)));
            }
        }
    }

    @Opcodes(NativeMemoir4752.CMD_FINISH_CUR_TURN_CS_REQ)
    public static class FinishCurTurn extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) {
            var st = session.getPlayer().getMemoirManager().finishMuseumTurn();
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_FINISH_CUR_TURN_SC_RSP,
                    NativeMemoir4752.encodeFinishCurTurnRsp(0)));
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_SYNC_MUSEUM_INFO_CHANGED_NOTIFY,
                    NativeMemoir4752.encodeSyncMuseumInfoChangedNotify(st)));
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_SYNC_MUSEUM_FUNDS_CHANGED_NOTIFY,
                    NativeMemoir4752.encodeSyncMuseumFundsNotify(st.funds)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_TAKE_COLLECT_REWARD_CS_REQ)
    public static class TakeCollectReward extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            int itemId = NativeMemoir4752.parseSingleUInt32(data, 5);
            var res = session.getPlayer().getMemoirManager().takeMuseumCollectReward(itemId);
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_TAKE_COLLECT_REWARD_SC_RSP,
                    NativeMemoir4752.encodeTakeCollectRewardRsp(res.retcode(), itemId, res.rewards())));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_MUSEUM_RANDOM_EVENT_QUERY_CS_REQ)
    public static class RandomEventQuery extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) {
            var st = session.getPlayer().getMemoirManager().getMuseumState();
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_MUSEUM_RANDOM_EVENT_QUERY_SC_RSP,
                    NativeMemoir4752.encodeMuseumRandomEventQueryRsp(0, st)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_MUSEUM_RANDOM_EVENT_SELECT_CS_REQ)
    public static class RandomEventSelect extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            var req = NativeMemoir4752.parseMuseumRandomSelectReq(data);
            int ret = session.getPlayer().getMemoirManager()
                    .selectMuseumRandomEvent(req.eventId(), req.choiceId());
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_MUSEUM_RANDOM_EVENT_SELECT_SC_RSP,
                    NativeMemoir4752.encodeMuseumRandomEventSelectRsp(ret, req.eventId(), req.choiceId())));
        }
    }
}
