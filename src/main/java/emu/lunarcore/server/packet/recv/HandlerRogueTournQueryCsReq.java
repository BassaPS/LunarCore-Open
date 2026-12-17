package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.NativeRogueLobby4752;

@Opcodes(CmdId.RogueTournQueryCsReq)
public class HandlerRogueTournQueryCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var response = new BasePacket(CmdId.RogueTournQueryScRsp);
        response.setData(session.getPlayer().getRogueTournManager().query());
        session.send(response);
    }

}
