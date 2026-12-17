package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.NativeRogueSystems4752;
import emu.lunarcore.game.rogue.RogueSystemsService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(1822)
public final class HandlerReviveRogueAvatarCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeRogueSystems4752.decodeReviveReq(data);
        var packet = new BasePacket(1853);
        packet.setData(RogueSystemsService.reviveAvatars(session.getPlayer(), req.avatarIds()));
        session.send(packet);
    }
}
