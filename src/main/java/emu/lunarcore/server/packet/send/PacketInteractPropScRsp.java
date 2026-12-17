package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.scene.entity.EntityProp;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeGameplay4752;

public class PacketInteractPropScRsp extends BasePacket {

    public PacketInteractPropScRsp(EntityProp prop) {
        super(CmdId.InteractPropScRsp);
        if (prop != null) {
            this.setData(NativeGameplay4752.encodeInteractPropScRsp(0, prop.getEntityId(), prop.getState().getVal()));
        } else {
            this.setData(NativeGameplay4752.encodeInteractPropScRsp(0, 0, 0));
        }
    }
}
