package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeFriendChat4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(CmdId.SendMsgCsReq)
public class HandlerSendMsgCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeFriendChat4752.parseSendMsgCsReq(data);

        for (int targetUid : req.targetUids()) {
            if (req.msgType() == 1 && !req.text().isEmpty()) {
                session.getPlayer().getChatManager().sendChat(targetUid, req.text());
            } else if (req.msgType() == 2 && req.emojiId() > 0) {
                session.getPlayer().getChatManager().sendChat(targetUid, req.emojiId());
            }
        }

        var rsp = new BasePacket(CmdId.SendMsgScRsp);
        rsp.setData(NativeFriendChat4752.encodeSendMsgScRsp(0));
        session.send(rsp);
    }

}
