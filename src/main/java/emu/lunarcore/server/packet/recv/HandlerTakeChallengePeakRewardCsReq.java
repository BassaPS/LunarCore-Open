package emu.lunarcore.server.packet.recv;

import java.util.ArrayList;
import emu.lunarcore.game.challenge.peak.ChallengePeakOpcodes;
import emu.lunarcore.game.challenge.peak.ChallengePeakPackets;
import emu.lunarcore.proto.peak4752.PeakProtocol4752.*;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(ChallengePeakOpcodes.TakeChallengePeakRewardCsReq)
public class HandlerTakeChallengePeakRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = TakeChallengePeakRewardCsReq.parseFrom(data);
        var ids = new ArrayList<Integer>(); for (int id : req.getNormalRewardIdList()) ids.add(id);
        ChallengePeakPackets.send(session, ChallengePeakOpcodes.TakeChallengePeakRewardScRsp, session.getPlayer().getChallengePeakManager().takeRewards(req.getPeakGroupId(), ids));
    }
}
