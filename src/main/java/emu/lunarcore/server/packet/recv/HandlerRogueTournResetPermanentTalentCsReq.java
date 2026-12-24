package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournResetPermanentTalentCsReq)
public final class HandlerRogueTournResetPermanentTalentCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.RogueTournResetPermanentTalentScRsp);
        packet.setData(session.getPlayer().getRogueTournManager().resetPermanentTalents());
        session.send(packet);
    }
}
