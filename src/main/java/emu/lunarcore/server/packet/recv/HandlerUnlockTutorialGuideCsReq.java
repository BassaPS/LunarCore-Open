package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeTutorial4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.send.PacketUnlockTutorialGuideScRsp;

@Opcodes(CmdId.UnlockTutorialGuideCsReq)
public class HandlerUnlockTutorialGuideCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeTutorial4752.readGuide(data, true);
        session.send(new PacketUnlockTutorialGuideScRsp(req.groupId(), req.type()));
    }
}
