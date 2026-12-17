package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.*;
import emu.lunarcore.proto.rogue4752.RogueProtocol4752.*;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;
import emu.lunarcore.server.packet.send.PacketSyncLineupNotify;

@Opcodes(CmdId.EnterRogueCsReq)
public final class HandlerEnterRogueCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        synchronized (session.getPlayer()) {
            var player = session.getPlayer(); var manager = player.getRogueManager(); var response = EnterRogueScRsp.newInstance().setRetcode(1);
            if (manager.resumeScene()) { session.send(CmdId.SyncServerSceneChangeNotify); response.setRetcode(0).setRogueGameInfo(manager.info()).setScene(NativeRogue4752.scene(player)).setLineup(NativeRogue4752.lineup(player)); }
            session.send(NativeRogue4752.packet(1833, response)); if (response.getRetcode() == 0) {manager.notifyPending();RogueDialogueService.publishCurrent(player);}
        }
    }
}
