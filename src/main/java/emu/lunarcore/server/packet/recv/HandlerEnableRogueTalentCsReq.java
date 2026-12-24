package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.NativeRogueSystems4752;
import emu.lunarcore.game.rogue.RogueSystemsService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.EnableRogueTalentCsReq)
public final class HandlerEnableRogueTalentCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        int talentId = NativeRogueSystems4752.decodeEnableTalentReq(data);
        var packet = new BasePacket(CmdId.EnableRogueTalentScRsp);
        packet.setData(RogueSystemsService.enableTalent(session.getPlayer(), talentId));
        session.send(packet);
    }
}
