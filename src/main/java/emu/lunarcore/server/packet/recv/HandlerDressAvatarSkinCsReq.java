package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeGameplay4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(CmdId.DressAvatarSkinCsReq)
public class HandlerDressAvatarSkinCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeGameplay4752.parseDressAvatarSkinCsReq(data);

        // Verify that we have the skin
        if (!session.getPlayer().getUnlocks().getAvatarSkins().contains(req.skinId())) {
            sendRsp(session, 1);
            return;
        }

        // Get avatar
        var avatar = session.getPlayer().getAvatarById(req.avatarId());
        if (avatar == null) {
            sendRsp(session, 1);
            return;
        }

        // Set skin
        avatar.setSkin(req.skinId());
        sendRsp(session, 0);
    }

    private static void sendRsp(GameSession session, int retcode) {
        session.send(new BasePacket(CmdId.DressAvatarSkinScRsp) {{
            setData(NativeGameplay4752.encodeDressAvatarSkinScRsp(retcode));
        }});
    }
}
