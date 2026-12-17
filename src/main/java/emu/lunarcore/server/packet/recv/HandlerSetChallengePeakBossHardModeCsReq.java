package emu.lunarcore.server.packet.recv;

import java.util.ArrayList;
import emu.lunarcore.game.challenge.peak.ChallengePeakOpcodes;
import emu.lunarcore.game.challenge.peak.ChallengePeakPackets;
import emu.lunarcore.proto.peak4752.PeakProtocol4752.*;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(ChallengePeakOpcodes.SetChallengePeakBossHardModeCsReq)
public class HandlerSetChallengePeakBossHardModeCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = SetChallengePeakBossHardModeCsReq.parseFrom(data);
        var manager = session.getPlayer().getChallengePeakManager();
        boolean accepted = manager.setHard(req.getPeakGroupId(), req.getIsHardMode());
        ChallengePeakPackets.send(session, ChallengePeakOpcodes.SetChallengePeakBossHardModeScRsp, SetChallengePeakBossHardModeScRsp.newInstance().setPeakGroupId(req.getPeakGroupId()).setIsHardMode(manager.hard(req.getPeakGroupId())).setRetcode(accepted ? 0 : 1));
    }
}
