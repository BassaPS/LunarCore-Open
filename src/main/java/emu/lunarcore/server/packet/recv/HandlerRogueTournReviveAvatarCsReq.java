package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournReviveAvatarCsReq)
public final class HandlerRogueTournReviveAvatarCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.RogueTournReviveAvatarScRsp);
        packet.setData(session.getPlayer().getRogueTournManager().reviveAvatars());
        session.send(packet);
    }
}
