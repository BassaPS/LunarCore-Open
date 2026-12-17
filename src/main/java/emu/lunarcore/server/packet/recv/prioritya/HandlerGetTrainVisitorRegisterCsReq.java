package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_GET_TRAIN_VISITOR_REGISTER_CS_REQ)
public class HandlerGetTrainVisitorRegisterCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) {
        var p = session.getPlayer().getPriorityAManager().getProgress();
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_GET_TRAIN_VISITOR_REGISTER_SC_RSP,
                NativePriorityA4752.getTrainVisitorRegisterRsp(0, p)));
    }
}
