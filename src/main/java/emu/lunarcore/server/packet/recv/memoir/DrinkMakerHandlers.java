package emu.lunarcore.server.packet.recv.memoir;

import emu.lunarcore.game.memoir.NativeMemoir4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

/** Packet handlers for DrinkMaker (杯の中の逸話, Panel 50009). */
public final class DrinkMakerHandlers {
    private DrinkMakerHandlers() {}

    @Opcodes(NativeMemoir4752.CMD_GET_DRINK_MAKER_DATA_CS_REQ)
    public static class GetDrinkMakerData extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) {
            var st = session.getPlayer().getMemoirManager().getDrinkMakerState();
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_GET_DRINK_MAKER_DATA_SC_RSP,
                    NativeMemoir4752.encodeGetDrinkMakerDataRsp(0, st)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_MAKE_DRINK_CS_REQ)
    public static class MakeDrink extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            var req = NativeMemoir4752.parseMakeDrinkReq(data);
            int nextSeq = session.getPlayer().getMemoirManager().makeDrink(req.guestSequenceId(), req.drink());
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_MAKE_DRINK_SC_RSP,
                    NativeMemoir4752.encodeMakeDrinkRsp(0, nextSeq, true)));
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_DRINK_UPDATE_TIPS_NOTIFY,
                    NativeMemoir4752.encodeDrinkTipsNotify(
                            session.getPlayer().getMemoirManager().getDrinkMakerState().tips)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_MAKE_MISSION_DRINK_CS_REQ)
    public static class MakeMissionDrink extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            var req = NativeMemoir4752.parseMakeMissionDrinkReq(data);
            var saved = session.getPlayer().getMemoirManager().makeMissionDrink(req.isSave(), req.drink());
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_MAKE_MISSION_DRINK_SC_RSP,
                    NativeMemoir4752.encodeMakeMissionDrinkRsp(0, true, req.isSave(), saved)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_END_DRINK_SEQUENCE_CS_REQ)
    public static class EndDrinkSequence extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) {
            var res = session.getPlayer().getMemoirManager().endDrinkSequence();
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_END_DRINK_SEQUENCE_SC_RSP,
                    NativeMemoir4752.encodeEndDrinkSequenceRsp(0, res.state(), res.guest(), res.rewards())));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_DRINK_CHALLENGE_CS_REQ)
    public static class DrinkChallenge extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            var req = NativeMemoir4752.parseDrinkChallengeReq(data);
            var res = session.getPlayer().getMemoirManager().completeDrinkChallenge(req.challengeId(), req.drink());
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_DRINK_CHALLENGE_SC_RSP,
                    NativeMemoir4752.encodeDrinkChallengeRsp(res.success() ? 0 : 1, req.challengeId(), res.success(), res.rewards())));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_DRINK_CHEERS_GET_DATA_CS_REQ)
    public static class CheersGetData extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) {
            var st = session.getPlayer().getMemoirManager().getDrinkMakerState();
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_DRINK_CHEERS_GET_DATA_SC_RSP,
                    NativeMemoir4752.encodeCheersGetDataRsp(0, st)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_DRINK_CHEERS_MAKE_CS_REQ)
    public static class CheersMakeDrink extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) throws Exception {
            var req = NativeMemoir4752.parseCheersMakeDrinkReq(data);
            var rec = session.getPlayer().getMemoirManager().makeCheersDrink(req.groupId(), req.guestId(), req.drink());
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_DRINK_CHEERS_MAKE_SC_RSP,
                    NativeMemoir4752.encodeCheersMakeDrinkRsp(0, rec)));
        }
    }

    @Opcodes(NativeMemoir4752.CMD_DRINK_CHEERS_NEXT_GROUP_CS_REQ)
    public static class CheersNextGroup extends PacketHandler {
        @Override
        public void handle(GameSession session, byte[] data) {
            int nextGroup = session.getPlayer().getMemoirManager().enterNextCheersGroup();
            session.send(NativeMemoir4752.packet(
                    NativeMemoir4752.CMD_DRINK_CHEERS_NEXT_GROUP_SC_RSP,
                    NativeMemoir4752.encodeCheersNextGroupRsp(0, nextGroup)));
        }
    }
}
