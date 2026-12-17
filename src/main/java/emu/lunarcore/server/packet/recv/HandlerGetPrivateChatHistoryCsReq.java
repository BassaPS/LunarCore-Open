package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeFriendChat4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.send.PacketGetPrivateChatHistoryScRsp;

@Opcodes(CmdId.GetPrivateChatHistoryCsReq)
public class HandlerGetPrivateChatHistoryCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeFriendChat4752.parseGetPrivateChatHistoryCsReq(data);
        int contactSide = req.contactSide() > 0 ? req.contactSide() : session.getPlayer().getUid();
        int targetSide = req.targetSide();
        var messages = session.getPlayer().getChatManager().getHistoryByUid(targetSide);

        session.send(new PacketGetPrivateChatHistoryScRsp(contactSide, targetSide, messages));
    }

}
