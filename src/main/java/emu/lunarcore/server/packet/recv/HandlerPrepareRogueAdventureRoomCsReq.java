package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.NativeRogueSystems4752;
import emu.lunarcore.game.rogue.RogueSystemsService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.PrepareRogueAdventureRoomCsReq)
public final class HandlerPrepareRogueAdventureRoomCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.PrepareRogueAdventureRoomScRsp);
        packet.setData(RogueSystemsService.prepareAdventureRoom(session.getPlayer()));
        session.send(packet);
    }
}
