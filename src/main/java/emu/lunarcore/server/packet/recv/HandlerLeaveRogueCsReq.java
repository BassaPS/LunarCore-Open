package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.*;
import emu.lunarcore.proto.rogue4752.RogueProtocol4752.*;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;
import emu.lunarcore.server.packet.send.PacketSyncLineupNotify;

@Opcodes(CmdId.LeaveRogueCsReq)
public final class HandlerLeaveRogueCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        synchronized (session.getPlayer()) {
            var player = session.getPlayer(); int ret = player.getRogueManager().leave(); var response = LeaveRogueScRsp.newInstance().setRetcode(ret);
            if (ret == 0) { session.send(CmdId.SyncServerSceneChangeNotify); response.setScene(NativeRogue4752.scene(player)).setLineup(NativeRogue4752.lineup(player)); }
            session.send(NativeRogue4752.packet(1891, response));
        }
    }
}
