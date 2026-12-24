package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.RogueSystemsService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.GetRogueTalentInfoCsReq)
public final class HandlerGetRogueTalentInfoCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) {
        var packet = new BasePacket(CmdId.GetRogueTalentInfoScRsp);
        packet.setData(RogueSystemsService.getTalentInfo(session.getPlayer()));
        session.send(packet);
    }
}
