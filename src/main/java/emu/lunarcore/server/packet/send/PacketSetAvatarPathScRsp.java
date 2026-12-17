package emu.lunarcore.server.packet.send;

import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeGameplay4752;

public class PacketSetAvatarPathScRsp extends BasePacket {

    public PacketSetAvatarPathScRsp(int pathId) {
        super(CmdId.SetAvatarPathScRsp);
        int retcode = pathId != 0 ? 0 : 1;
        this.setData(NativeGameplay4752.encodeSetAvatarPathScRsp(retcode, pathId));
    }
}
