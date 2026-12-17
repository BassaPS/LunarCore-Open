package emu.lunarcore.server.packet.recv;

import java.util.ArrayList;
import emu.lunarcore.game.challenge.peak.ChallengePeakOpcodes;
import emu.lunarcore.game.challenge.peak.ChallengePeakPackets;
import emu.lunarcore.proto.peak4752.PeakProtocol4752.*;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(ChallengePeakOpcodes.GetChallengePeakDataCsReq)
public class HandlerGetChallengePeakDataCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        ChallengePeakPackets.send(session, ChallengePeakOpcodes.GetChallengePeakDataScRsp, session.getPlayer().getChallengePeakManager().data());
    }
}
