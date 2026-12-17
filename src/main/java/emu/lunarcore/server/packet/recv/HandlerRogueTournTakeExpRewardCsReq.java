package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournTakeExpRewardCsReq)
public final class HandlerRogueTournTakeExpRewardCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.RogueTournTakeExpRewardScRsp);
        packet.setData(session.getPlayer().getRogueTournManager().takeExpRewards(NativeRogueTourn4752.expClaim(data)));
        session.send(packet);
    }
}

