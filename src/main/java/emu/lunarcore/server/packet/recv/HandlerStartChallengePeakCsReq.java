package emu.lunarcore.server.packet.recv;

import java.util.ArrayList;
import emu.lunarcore.game.challenge.peak.ChallengePeakOpcodes;
import emu.lunarcore.game.challenge.peak.ChallengePeakPackets;
import emu.lunarcore.proto.peak4752.PeakProtocol4752.*;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(ChallengePeakOpcodes.StartChallengePeakCsReq)
public class HandlerStartChallengePeakCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = StartChallengePeakCsReq.parseFrom(data);
        var ids = new ArrayList<Integer>(); for (int id : req.getPeakAvatarIdList()) ids.add(id);
        var result = session.getPlayer().getChallengePeakManager().start(req.getPeakId(), req.getBossBuffId(), ids);
        ChallengePeakPackets.send(session, ChallengePeakOpcodes.StartChallengePeakScRsp, StartChallengePeakScRsp.newInstance().setRetcode(result.getVal()));
    }
}
