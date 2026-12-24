package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournReEnterRogueCocoonStageCsReq)
public final class HandlerRogueTournReEnterRogueCocoonStageCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.RogueTournReEnterRogueCocoonStageScRsp);
        packet.setData(session.getPlayer().getRogueTournManager().reEnterCocoonStage());
        session.send(packet);
    }
}
