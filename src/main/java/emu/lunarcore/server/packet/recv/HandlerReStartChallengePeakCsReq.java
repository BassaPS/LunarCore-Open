package emu.lunarcore.server.packet.recv;

import java.util.ArrayList;
import emu.lunarcore.game.challenge.peak.ChallengePeakOpcodes;
import emu.lunarcore.game.challenge.peak.ChallengePeakPackets;
import emu.lunarcore.proto.peak4752.PeakProtocol4752.*;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(ChallengePeakOpcodes.ReStartChallengePeakCsReq)
public class HandlerReStartChallengePeakCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var result = session.getPlayer().getChallengePeakManager().restart();
        ChallengePeakPackets.send(session, ChallengePeakOpcodes.ReStartChallengePeakScRsp, ReStartChallengePeakScRsp.newInstance().setRetcode(result.getVal()));
    }
}
