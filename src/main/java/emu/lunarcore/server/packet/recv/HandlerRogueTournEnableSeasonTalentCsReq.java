package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournEnableSeasonTalentCsReq)
public final class HandlerRogueTournEnableSeasonTalentCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        int id = NativeRogueTourn4752.decodeUint32(data, 11); byte[] out = session.getPlayer().getRogueTournManager().enableSeasonTalent(id);
        var packet = new BasePacket(CmdId.RogueTournEnableSeasonTalentScRsp);
        packet.setData(out);
        session.send(packet);
    }
}
