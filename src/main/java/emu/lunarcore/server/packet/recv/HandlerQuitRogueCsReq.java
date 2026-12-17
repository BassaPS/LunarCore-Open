package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.*;
import emu.lunarcore.proto.rogue4752.RogueProtocol4752.*;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;
import emu.lunarcore.server.packet.send.PacketSyncLineupNotify;

@Opcodes(CmdId.QuitRogueCsReq)
public final class HandlerQuitRogueCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        synchronized (session.getPlayer()) {
            var manager = session.getPlayer().getRogueManager(); int ret = manager.quit();
            if (ret == 0) manager.notifyStatus();
            session.send(NativeRogue4752.packet(1859, QuitRogueScRsp.newInstance().setRetcode(ret).setRogueGameInfo(manager.info())));
        }
    }
}
