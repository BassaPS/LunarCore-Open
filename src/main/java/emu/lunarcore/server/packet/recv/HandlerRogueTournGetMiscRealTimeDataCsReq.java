package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

/** Primary6076/6027: fully initialized, read-only DU exit counters. */
@Opcodes(CmdId.RogueTournGetMiscRealTimeDataCsReq)
public final class HandlerRogueTournGetMiscRealTimeDataCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) {
        var packet = new BasePacket(CmdId.RogueTournGetMiscRealTimeDataScRsp);
        packet.setData(NativeRogueTourn4752.miscRealTimeData());
        session.send(packet);
    }
}
