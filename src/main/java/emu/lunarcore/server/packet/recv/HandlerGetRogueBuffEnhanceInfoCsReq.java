package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

/** Read-only native Classic upgrade offers; costs come from the versioned pinned compatibility policy. */
@Opcodes(CmdId.GetRogueBuffEnhanceInfoCsReq)
public final class HandlerGetRogueBuffEnhanceInfoCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) {
        var response = new BasePacket(CmdId.GetRogueBuffEnhanceInfoScRsp);
        try{emu.lunarcore.game.rogue.NativeRogueEnhance4752.queryRequest(data);response.setData(session.getPlayer().getRogueManager().enhancementInfo());}
        catch(java.io.IOException invalid){response.setData(emu.lunarcore.game.rogue.NativeRogueEnhance4752.query(5,java.util.List.of()));}
        session.send(response);
    }
}
