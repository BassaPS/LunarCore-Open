package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.NativeChallenge4752;
import emu.lunarcore.game.challenge.ChallengeInstance;
import emu.lunarcore.server.packet.Retcode;
import emu.lunarcore.server.packet.send.PacketStartPartialChallengeScRsp;

@Opcodes(CmdId.StartPartialChallengeCsReq)
public class HandlerStartPartialChallengeCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeChallenge4752.parsePartial(data);

        var player = session.getPlayer();
        var instance = player.getInstance(ChallengeInstance.class);
        boolean restarted = instance != null && instance.getChallengeId() == req.getChallengeId()
                && instance.restartPartialPhase(req.getIsFirstHalf() ? 1 : 2, req.getBuffId());
        session.send(new PacketStartPartialChallengeScRsp(player, instance,
                restarted ? 0 : Retcode.CHALLENGE_NOT_DOING.getVal()));
    }

}
