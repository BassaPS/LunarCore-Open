package emu.lunarcore.server.packet.recv.misc;

import emu.lunarcore.game.misc.NativeMisc4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeMisc4752.CMD_FINISH_SECTION_ID_CS_REQ)
public class HandlerFinishSectionIdCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int sectionId = NativeMisc4752.parseUInt32(data, 13);
        var rewards = session.getPlayer().getMiscSystemsManager().finishMessageSection(sectionId);
        session.send(NativeMisc4752.packet(NativeMisc4752.CMD_FINISH_SECTION_ID_SC_RSP, NativeMisc4752.finishSectionIdRsp(0, sectionId, rewards)));
    }
}
