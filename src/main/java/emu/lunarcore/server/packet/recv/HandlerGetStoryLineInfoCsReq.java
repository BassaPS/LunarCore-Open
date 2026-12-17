package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeMission4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(CmdId.GetStoryLineInfoCsReq)
public class HandlerGetStoryLineInfoCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.GetStoryLineInfoScRsp);
        packet.setData(NativeMission4752.encodeStoryLineInfoScRsp(session.getPlayer().getMissionManager()));
        session.send(packet);
    }
}
