package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

/** Native Classic enhancement: debit the active run wallet after validating the owned next level. */
@Opcodes(CmdId.EnhanceRogueBuffCsReq)
public final class HandlerSimulatedRogueEnhanceRogueBuffCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) {
        var response = new BasePacket(CmdId.EnhanceRogueBuffScRsp);
        try{int buffId=emu.lunarcore.game.rogue.NativeRogueEnhance4752.request(data);response.setData(session.getPlayer().getRogueManager().enhanceBuff(buffId,session.getRequestPacketId()));}
        catch(java.io.IOException invalid){response.setData(emu.lunarcore.game.rogue.NativeRogueEnhance4752.result(5,0,0));}
        session.send(response);
    }
}
