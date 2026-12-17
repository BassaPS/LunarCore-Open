package emu.lunarcore.game.challenge.peak;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import us.hebi.quickbuf.ProtoMessage;

public final class ChallengePeakPackets {
    private ChallengePeakPackets() {}
    public static void send(GameSession session, int opcode, ProtoMessage<?> response) {
        var packet = new BasePacket(opcode); packet.setData(response); session.send(packet);
    }
}
