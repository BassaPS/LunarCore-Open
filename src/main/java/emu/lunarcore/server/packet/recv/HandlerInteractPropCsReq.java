package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.scene.entity.EntityProp;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeGameplay4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.send.PacketInteractPropScRsp;

@Opcodes(CmdId.InteractPropCsReq)
public class HandlerInteractPropCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeGameplay4752.parseInteractPropCsReq(data);

        EntityProp prop = session.getPlayer().interactWithProp(req.interactId(), req.propEntityId());

        session.send(new PacketInteractPropScRsp(prop));
    }

}
