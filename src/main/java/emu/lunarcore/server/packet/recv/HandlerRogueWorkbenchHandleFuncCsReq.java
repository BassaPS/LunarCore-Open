package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.NativeRogueSystems4752;
import emu.lunarcore.game.rogue.RogueSystemsService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueWorkbenchHandleFuncCsReq)
public final class HandlerRogueWorkbenchHandleFuncCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var r = NativeRogueSystems4752.decodeWorkbenchHandleReq(data); byte[] out = RogueSystemsService.handleWorkbenchFunc(session.getPlayer(), r);
        var packet = new BasePacket(CmdId.RogueWorkbenchHandleFuncScRsp);
        packet.setData(out);
        session.send(packet);
    }
}
