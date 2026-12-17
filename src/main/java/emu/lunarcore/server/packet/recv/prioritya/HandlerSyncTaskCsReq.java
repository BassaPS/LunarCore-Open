package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_SYNC_TASK_CS_REQ)
public class HandlerSyncTaskCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        String key = NativePriorityA4752.parseString(data, 10);
        int ret = session.getPlayer().getPriorityAManager().syncTask(key);
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_SYNC_TASK_SC_RSP,
                NativePriorityA4752.syncTaskRsp(ret, key)));
    }
}
