package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeGameplay4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(CmdId.TakeOffAvatarSkinCsReq)
public class HandlerTakeOffAvatarSkinCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int avatarId = NativeGameplay4752.parseTakeOffAvatarSkinCsReq(data);

        var avatar = session.getPlayer().getAvatarById(avatarId);
        if (avatar == null) {
            sendRsp(session, 1);
            return;
        }

        avatar.setSkin(0);
        sendRsp(session, 0);
    }

    private static void sendRsp(GameSession session, int retcode) {
        session.send(new BasePacket(CmdId.TakeOffAvatarSkinScRsp) {{
            setData(NativeGameplay4752.encodeTakeOffAvatarSkinScRsp(retcode));
        }});
    }
}
