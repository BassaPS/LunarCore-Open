package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_RESET_MAP_ROTATION_REGION_CS_REQ)
public class HandlerResetMapRotationRegionCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        byte[] motion = NativePriorityS4752.extractRawMessageField(data, 12);
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_RESET_MAP_ROTATION_REGION_SC_RSP,
                NativePriorityS4752.resetMapRotationRegionRsp(0, 1, motion)));
    }
}
