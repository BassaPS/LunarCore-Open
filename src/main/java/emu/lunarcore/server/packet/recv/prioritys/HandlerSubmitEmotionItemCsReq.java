package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_SUBMIT_EMOTION_ITEM_CS_REQ)
public class HandlerSubmitEmotionItemCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityS4752.parseSubmitEmotionItemReq(data);
        int retcode = session.getPlayer().getMiscSystemsManager()
                .submitHeartDialEmotionItems(req.scriptId(), req.items());
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_SUBMIT_EMOTION_ITEM_SC_RSP,
                NativePriorityS4752.submitEmotionItemRsp(retcode, req.scriptId())));
    }
}
