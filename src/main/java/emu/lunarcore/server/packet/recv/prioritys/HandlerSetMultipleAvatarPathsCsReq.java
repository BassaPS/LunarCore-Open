package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_SET_MULTIPLE_AVATAR_PATHS_CS_REQ)
public class HandlerSetMultipleAvatarPathsCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var pathIds = NativePriorityS4752.parseSetMultipleAvatarPathsReq(data);
        int retcode = 0;
        if (pathIds.isEmpty()) {
            retcode = 1;
        } else {
            for (int pathId : pathIds) {
                if (session.getPlayer().setAvatarPath(pathId) == 0) {
                    retcode = 1;
                }
            }
        }
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_SET_MULTIPLE_AVATAR_PATHS_SC_RSP,
                NativePriorityS4752.setMultipleAvatarPathsRsp(retcode)));
    }
}
