package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_SET_GENDER_CS_REQ)
public class HandlerSetGenderCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int gender = NativePriorityA4752.parseUInt32(data, 6);
        var res = session.getPlayer().getPriorityAManager().setPlayerGender(gender);
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_SET_GENDER_SC_RSP,
                NativePriorityA4752.setGenderRsp(res.retcode(), res.newPathId())));
    }
}
