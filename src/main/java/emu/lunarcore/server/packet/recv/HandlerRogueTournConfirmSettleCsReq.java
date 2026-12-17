package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournConfirmSettleCsReq)
public final class HandlerRogueTournConfirmSettleCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.RogueTournConfirmSettleScRsp);
        packet.setData(session.getPlayer().getRogueTournManager().confirm(NativeRogueTourn4752.confirm(data)));
        session.send(packet);
    }
}

