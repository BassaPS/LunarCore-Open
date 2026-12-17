package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournGetPermanentTalentInfoCsReq)
public final class HandlerRogueTournGetPermanentTalentInfoCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) {
        var response = new BasePacket(CmdId.RogueTournGetPermanentTalentInfoScRsp);
        response.setData(session.getPlayer().getRogueTournManager().getPermanentTalentInfo());
        session.send(response);
    }
}
