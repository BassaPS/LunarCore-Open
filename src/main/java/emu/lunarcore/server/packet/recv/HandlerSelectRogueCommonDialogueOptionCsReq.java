package emu.lunarcore.server.packet.recv;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;
import emu.lunarcore.game.rogue.RogueDialogueService;
import emu.lunarcore.proto.dialogue4752.RogueDialogueProtocol4752.SelectRogueCommonDialogueOptionCsReq;
@Opcodes(CmdId.SelectRogueCommonDialogueOptionCsReq)
public final class HandlerSelectRogueCommonDialogueOptionCsReq extends PacketHandler {
    @Override public void handle(GameSession session,byte[] body)throws Exception{
        var request=SelectRogueCommonDialogueOptionCsReq.parseFrom(body);var packet=new BasePacket(CmdId.SelectRogueCommonDialogueOptionScRsp);
        synchronized(session.getPlayer()){
            var response=RogueDialogueService.select(session.getPlayer(),request.getAIAFEKGBFIF(),request.getHAFOKMHCGFM());packet.setData(response);session.send(packet);
            if(response.getRetcode()==0)RogueDialogueService.afterSelect(session.getPlayer());
        }
    }
}
