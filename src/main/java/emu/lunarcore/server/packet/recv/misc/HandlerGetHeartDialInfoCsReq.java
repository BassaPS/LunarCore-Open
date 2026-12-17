package emu.lunarcore.server.packet.recv.misc;

import emu.lunarcore.game.misc.NativeMisc4752;
import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeMisc4752.CMD_GET_HEART_DIAL_INFO_CS_REQ)
public class HandlerGetHeartDialInfoCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        session.send(NativePriorityS4752.packet(
                NativeMisc4752.CMD_GET_HEART_DIAL_INFO_SC_RSP,
                NativePriorityS4752.getHeartDialInfoRsp(0, session.getPlayer().getMiscSystemsProgress())));
    }
}
