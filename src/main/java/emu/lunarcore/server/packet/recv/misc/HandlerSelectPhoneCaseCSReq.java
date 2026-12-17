package emu.lunarcore.server.packet.recv.misc;

import emu.lunarcore.game.misc.NativeMisc4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeMisc4752.CMD_SELECT_PHONE_CASE_CS_REQ)
public class HandlerSelectPhoneCaseCSReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int caseId = NativeMisc4752.parseUInt32(data, 6);
        int prev = session.getPlayer().getMiscSystemsManager().selectPhoneCase(caseId);
        session.send(NativeMisc4752.packet(NativeMisc4752.CMD_SELECT_PHONE_CASE_SC_RSP, NativeMisc4752.selectPhoneCaseRsp(0, prev, caseId)));
    }
}
