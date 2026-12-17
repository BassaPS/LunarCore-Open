package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeActivity4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(CmdId.GetTrialActivityDataCsReq)
public class HandlerGetTrialActivityDataCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var packet = new BasePacket(CmdId.GetTrialActivityDataScRsp);
        packet.setData(NativeActivity4752.encodeTrialActivityDataScRsp(session.getPlayer()));
        session.send(packet);
    }
}
