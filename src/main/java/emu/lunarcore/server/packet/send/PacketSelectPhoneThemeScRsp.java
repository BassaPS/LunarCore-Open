package emu.lunarcore.server.packet.send;

import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeGameplay4752;

public class PacketSelectPhoneThemeScRsp extends BasePacket {

    public PacketSelectPhoneThemeScRsp() {
        super(CmdId.SelectPhoneThemeScRsp);
        this.setData(NativeGameplay4752.encodeSelectPhoneThemeScRsp(1, 0, 0));
    }

    public PacketSelectPhoneThemeScRsp(int themeId) {
        this(themeId, themeId);
    }

    public PacketSelectPhoneThemeScRsp(int prevThemeId, int themeId) {
        super(CmdId.SelectPhoneThemeScRsp);
        this.setData(NativeGameplay4752.encodeSelectPhoneThemeScRsp(0, prevThemeId, themeId));
    }
}
