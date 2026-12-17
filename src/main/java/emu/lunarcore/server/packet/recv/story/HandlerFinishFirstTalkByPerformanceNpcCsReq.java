package emu.lunarcore.server.packet.recv.story;

import emu.lunarcore.game.mission.NativeStory4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeStory4752.CMD_FINISH_FIRST_TALK_PERF_CS_REQ)
public class HandlerFinishFirstTalkByPerformanceNpcCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int perfId = NativeStory4752.parseUInt32(data, 7);
        var p = session.getPlayer().getMissionProgress();
        p.normalize();
        if (perfId > 0 && p.finishedFirstTalkPerformanceIds.add(perfId)) {
            session.getPlayer().save();
        }
        session.send(NativeStory4752.packet(NativeStory4752.CMD_FINISH_FIRST_TALK_PERF_SC_RSP, NativeStory4752.finishFirstTalkPerfRsp(0, perfId)));
    }
}
