package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(CmdId.CommonRogueQueryCsReq)
public class HandlerCommonRogueQueryCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var response = new emu.lunarcore.server.packet.BasePacket(CmdId.CommonRogueQueryScRsp);
        try { response.setData(emu.lunarcore.game.rogue.NativeRogueCommonQuery4752.response(data)); }
        catch (java.io.IOException invalid) { response.setData(new byte[] {80, 1}); }
        session.send(response);
    }

}
