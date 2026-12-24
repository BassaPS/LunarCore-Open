package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.NativeRogueSystems4752;
import emu.lunarcore.game.rogue.RogueSystemsService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.FinishAeonDialogueGroupCsReq)
public final class HandlerFinishAeonDialogueGroupCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        int id = NativeRogueSystems4752.decodeFinishAeonDialogueReq(data); byte[] out = RogueSystemsService.finishAeonDialogue(session.getPlayer(), id);
        var packet = new BasePacket(CmdId.FinishAeonDialogueGroupScRsp);
        packet.setData(out);
        session.send(packet);
    }
}
