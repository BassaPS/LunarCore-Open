package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_ACCEPTED_PAM_MISSION_EXPIRE_CS_REQ)
public class HandlerAcceptedPamMissionExpireCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int missionId = NativePriorityA4752.parseUInt32(data, 5);
        int ret = session.getPlayer().getPriorityAManager().expirePamMission(missionId);
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_ACCEPTED_PAM_MISSION_EXPIRE_SC_RSP,
                NativePriorityA4752.acceptedPamMissionExpireRsp(ret)));
    }
}
