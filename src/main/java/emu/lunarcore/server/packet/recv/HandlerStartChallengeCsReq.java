package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.NativeChallenge4752;

@Opcodes(CmdId.StartChallengeCsReq)
public class HandlerStartChallengeCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeChallenge4752.parseStart(data);

        // Start challenge
        session.getPlayer().getChallengeManager().startChallenge(req.challengeId(), req.firstLineup(),
                req.secondLineup(), req.firstBuff(), req.secondBuff());
    }

}
