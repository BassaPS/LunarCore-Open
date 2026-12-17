package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(6016)
public final class HandlerRogueTournReEnterRogueCocoonStageCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(6030);
        packet.setData(session.getPlayer().getRogueTournManager().reEnterCocoonStage());
        session.send(packet);
    }
}
