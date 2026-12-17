package emu.lunarcore.server.packet.recv;

import emu.lunarcore.data.GameData;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.NativeTutorial4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(CmdId.FinishTutorialGuideCsReq)
public class HandlerFinishTutorialGuideCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeTutorial4752.readGuide(data, false);
        
        var excel = GameData.getTutorialGuideExcelMap().get(req.groupId());
        
        var response = new BasePacket(CmdId.FinishTutorialGuideScRsp);
        response.setData(NativeTutorial4752.finishGuide(excel, req.type()));
        session.send(response);
    }

}
