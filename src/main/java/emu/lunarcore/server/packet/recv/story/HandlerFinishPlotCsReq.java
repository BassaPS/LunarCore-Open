package emu.lunarcore.server.packet.recv.story;

import emu.lunarcore.game.mission.NativeStory4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeStory4752.CMD_FINISH_PLOT_CS_REQ)
public class HandlerFinishPlotCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int plotId = NativeStory4752.parseUInt32(data, 4);
        var p = session.getPlayer().getMissionProgress();
        p.normalize();
        if (plotId > 0 && p.finishedPlotIds.add(plotId)) {
            session.getPlayer().save();
        }
        session.send(NativeStory4752.packet(NativeStory4752.CMD_FINISH_PLOT_SC_RSP, NativeStory4752.finishPlotRsp(0, plotId)));
    }
}
