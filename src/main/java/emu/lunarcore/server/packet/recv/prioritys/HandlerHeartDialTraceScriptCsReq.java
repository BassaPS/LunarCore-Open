package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_HEART_DIAL_TRACE_SCRIPT_CS_REQ)
public class HandlerHeartDialTraceScriptCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityS4752.parseHeartDialTraceScriptReq(data);
        boolean ok = session.getPlayer().getMiscSystemsManager()
                .traceHeartDialScript(req.scriptId(), req.step());
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_HEART_DIAL_TRACE_SCRIPT_SC_RSP,
                NativePriorityS4752.heartDialTraceScriptRsp(ok ? 0 : 1, req.scriptId(), req.step())));
    }
}
