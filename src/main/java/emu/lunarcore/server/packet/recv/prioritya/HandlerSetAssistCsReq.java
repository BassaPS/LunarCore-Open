package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_SET_ASSIST_CS_REQ)
public class HandlerSetAssistCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityA4752.parseSetAssistReq(data);
        int ret = session.getPlayer().getPriorityAManager().setAssist(req.uid(), req.avatarId());
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_SET_ASSIST_SC_RSP,
                NativePriorityA4752.setAssistRsp(ret, req.uid(), req.avatarId())));
    }
}
