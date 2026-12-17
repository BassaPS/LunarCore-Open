package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.*;
import emu.lunarcore.proto.rogue4752.RogueProtocol4752.*;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;
import emu.lunarcore.server.packet.send.PacketSyncLineupNotify;

@Opcodes(CmdId.GetRogueInfoCsReq)
public final class HandlerGetRogueInfoCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        synchronized (session.getPlayer()) {
            session.send(NativeRogue4752.packet(1854, GetRogueInfoScRsp.newInstance().setRogueGameInfo(session.getPlayer().getRogueManager().info())));
        }
    }
}
