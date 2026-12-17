package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.*;
import emu.lunarcore.proto.rogue4752.RogueProtocol4752.*;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;
import emu.lunarcore.server.packet.send.PacketSyncLineupNotify;

@Opcodes(CmdId.StartRogueCsReq)
public final class HandlerStartRogueCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        synchronized (session.getPlayer()) {
            var player = session.getPlayer(); var manager = player.getRogueManager();
            int ret = 1;
            try { ret = manager.start(StartRogueCsReq.parseFrom(data)); } catch (java.io.IOException | IllegalArgumentException ignored) {}
            var response = StartRogueScRsp.newInstance().setRetcode(ret);
            if (ret == 0) {
                var run = manager.run();
                var coin = SyncRogueCommonActionResultScNotify.newInstance().setDisplayTypeValue(1).setDLOJFEEHLIJ(101);
                coin.addCLGGKLNPLCK(MAOKMPOELCO.newInstance().setSourceValue(16).setQueuePosition(1).setDetail(PKHKEEKIODC.newInstance().setDDCLCNPONOH(NPCIGEBNOFG.newInstance().setNum(run.coin))));
                session.send(NativeRogue4752.packet(5698, coin));
                session.send(NativeRogue4752.packet(1828, SyncRogueVirtualItemInfoScNotify.newInstance().setNIKDPODBIEF(NativeRogue4752.virtualItems(player.getRogueProgress()))));
                manager.notifyStatus();
                session.send(NativeRogue4752.packet(1838, SyncRogueMapRoomScNotify.newInstance().setMapId(run.mapId).setHNEANMNJHDB(NativeRogue4752.room(run.currentRoom()).setCAGDNHCOCKMValue(2))));
                session.send(CmdId.SyncServerSceneChangeNotify); manager.notifyRoom(run.currentRoom());
                session.send(new PacketSyncLineupNotify(player.getCurrentLineup()));
                response.setRogueGameInfo(manager.info()).setLineup(NativeRogue4752.lineup(player)).setScene(NativeRogue4752.scene(player));
            }
            session.send(NativeRogue4752.packet(1842, response));
            if (ret == 0) {session.send(NativeRogue4752.packet(5684, CommonRogueUpdateScNotify.newInstance().setBMGOLFNGHGH(KPIHDPGDMKB.newInstance().setOCAGIAKNGPG(manager.run().areaId).setDGJPGMGPCCE(manager.run().areaId + 1))));RogueDialogueService.publishCurrent(player);}
        }
    }
}
