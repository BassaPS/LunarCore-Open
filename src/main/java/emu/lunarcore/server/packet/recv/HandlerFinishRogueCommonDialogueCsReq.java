package emu.lunarcore.server.packet.recv;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;
import emu.lunarcore.game.rogue.RogueDialogueService;
import emu.lunarcore.proto.dialogue4752.RogueDialogueProtocol4752.*;
@Opcodes(CmdId.FinishRogueCommonDialogueCsReq)
public final class HandlerFinishRogueCommonDialogueCsReq extends PacketHandler {
    @Override public void handle(GameSession session,byte[] body)throws Exception{
        var request=FinishRogueCommonDialogueCsReq.parseFrom(body);int code=RogueDialogueService.finish(session.getPlayer(),request.getAIAFEKGBFIF());
        var packet=new BasePacket(CmdId.FinishRogueCommonDialogueScRsp);packet.setData(LPDPAJGFBMM.newInstance().setRetcode(code));session.send(packet);
        if(code==0)RogueDialogueService.afterFinish(session.getPlayer());
    }
}
