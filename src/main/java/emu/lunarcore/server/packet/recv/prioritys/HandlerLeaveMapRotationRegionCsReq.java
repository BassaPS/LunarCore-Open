package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_LEAVE_MAP_ROTATION_REGION_CS_REQ)
public class HandlerLeaveMapRotationRegionCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        byte[] motion = NativePriorityS4752.extractRawMessageField(data, 3);
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_LEAVE_MAP_ROTATION_REGION_SC_RSP,
                NativePriorityS4752.leaveMapRotationRegionRsp(0, 1, motion)));
    }
}
