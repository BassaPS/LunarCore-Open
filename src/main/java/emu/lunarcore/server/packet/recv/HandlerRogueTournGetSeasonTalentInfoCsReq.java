package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournGetSeasonTalentInfoCsReq)
public final class HandlerRogueTournGetSeasonTalentInfoCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.RogueTournGetSeasonTalentInfoScRsp);
        packet.setData(session.getPlayer().getRogueTournManager().getSeasonTalentInfo());
        session.send(packet);
    }
}
