package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.avatar.AvatarMultiPath;
import emu.lunarcore.game.avatar.GameAvatar;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeGameplay4752;

public class PacketAvatarPathChangedNotify extends BasePacket {

    public PacketAvatarPathChangedNotify(GameAvatar avatar, AvatarMultiPath path) {
        super(CmdId.AvatarPathChangedNotify);
        this.setData(NativeGameplay4752.encodeAvatarPathChangedNotify(avatar.getAvatarId(), path.getExcelId()));
    }
}
