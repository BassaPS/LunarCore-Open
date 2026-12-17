package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournEnterRogueCocoonSceneCsReq)
public final class HandlerRogueTournEnterRogueCocoonSceneCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeRogueTourn4752.decodeCocoonEnter(data);
        var response = new BasePacket(CmdId.RogueTournEnterRogueCocoonSceneScRsp);
        response.setData(session.getPlayer().getRogueTournManager().enterCocoonScene(req));
        session.send(response);
    }
}
