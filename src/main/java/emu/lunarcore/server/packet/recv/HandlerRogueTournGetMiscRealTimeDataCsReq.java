package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

/** Primary6076/6027: fully initialized, read-only DU exit counters. */
@Opcodes(6076)
public final class HandlerRogueTournGetMiscRealTimeDataCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) {
        var packet = new BasePacket(6027);
        packet.setData(NativeRogueTourn4752.miscRealTimeData());
        session.send(packet);
    }
}
