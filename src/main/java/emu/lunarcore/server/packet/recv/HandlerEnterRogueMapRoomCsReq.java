package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.*;
import emu.lunarcore.proto.rogue4752.RogueProtocol4752.*;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;
import emu.lunarcore.server.packet.send.PacketSyncLineupNotify;

@Opcodes(CmdId.EnterRogueMapRoomCsReq)
public final class HandlerEnterRogueMapRoomCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        synchronized (session.getPlayer()) {
            var player = session.getPlayer(); var manager = player.getRogueManager(); int ret = 1;
            try { var request = EnterRogueMapRoomCsReq.parseFrom(data); ret = manager.enter(request.getMAJKFIMPOOF(), request.getRoomId()); } catch (java.io.IOException | IllegalArgumentException ignored) {}
            var response = EnterRogueMapRoomScRsp.newInstance().setRetcode(ret);
            if (ret == 0) {
                var run = manager.run(); manager.notifyRoom(run.currentRoom());
                session.send(new PacketSyncLineupNotify(player.getCurrentLineup()));
                response.setANHDBMOPGDC(run.currentSiteId).setLineup(NativeRogue4752.lineup(player)).setScene(NativeRogue4752.scene(player));
            }
            session.send(NativeRogue4752.packet(1801, response));
            if(ret==0)RogueDialogueService.publishCurrent(player);
        }
    }
}
