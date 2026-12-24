package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.*;
import emu.lunarcore.proto.rogue4752.RogueProtocol4752.*;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;
import emu.lunarcore.server.packet.send.PacketSyncLineupNotify;

@Opcodes(CmdId.NONE)
public final class HandlerHandleRogueCommonPendingActionCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        synchronized (session.getPlayer()) {
            var player = session.getPlayer(); byte[] response = null;
            try { if (player.getInstance() != null) response = player.getInstance().handleRogueCommonPending(data); } catch (java.io.IOException | IllegalArgumentException ignored) {}
            if (response == null) response = HandleRogueCommonPendingActionScRsp.newInstance().setRetcode(1).toByteArray();
            BasePacket packet = new BasePacket(CmdId.HandleRogueCommonPendingActionScRsp); packet.setData(response); session.send(packet);
            var classic = player.getInstance(RogueInstance.class); if (classic != null) {classic.getManager().notifyPending();RogueDialogueService.afterPending(player);}
        }
    }
}
