package emu.lunarcore.server.packet.recv;

import java.util.ArrayList;
import emu.lunarcore.game.challenge.peak.ChallengePeakOpcodes;
import emu.lunarcore.game.challenge.peak.ChallengePeakPackets;
import emu.lunarcore.proto.peak4752.PeakProtocol4752.*;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(ChallengePeakOpcodes.SetChallengePeakMobLineupAvatarCsReq)
public class HandlerSetChallengePeakMobLineupAvatarCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = SetChallengePeakMobLineupAvatarCsReq.parseFrom(data);
        boolean accepted = session.getPlayer().getChallengePeakManager().setLineups(req.getPeakGroupId(), req.getLineupList());
        ChallengePeakPackets.send(session, ChallengePeakOpcodes.SetChallengePeakMobLineupAvatarScRsp, SetChallengePeakMobLineupAvatarScRsp.newInstance().setRetcode(accepted ? 0 : 1));
    }
}
