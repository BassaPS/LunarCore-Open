package emu.lunarcore.server.packet.recv;

import java.util.ArrayList;
import emu.lunarcore.game.challenge.peak.ChallengePeakOpcodes;
import emu.lunarcore.game.challenge.peak.ChallengePeakPackets;
import emu.lunarcore.proto.peak4752.PeakProtocol4752.*;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(ChallengePeakOpcodes.ConfirmChallengePeakSettleCsReq)
public class HandlerConfirmChallengePeakSettleCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = ConfirmChallengePeakSettleCsReq.parseFrom(data);
        var run = session.getPlayer().getChallengePeakProgress().run;
        boolean settled = run != null && run.active && run.status == 2 && run.levelId == req.getPeakId();
        ChallengePeakPackets.send(session, ChallengePeakOpcodes.ConfirmChallengePeakSettleScRsp, ConfirmChallengePeakSettleScRsp.newInstance().setPeakId(req.getPeakId()).setIOBCIMIPEOM(req.getIOBCIMIPEOM()).setRetcode(settled ? 0 : 1));
    }
}
