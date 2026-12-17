package emu.lunarcore.server.packet.send;

import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeTutorial4752;

public class PacketUnlockTutorialGuideScRsp extends BasePacket {
    public PacketUnlockTutorialGuideScRsp(int groupId, int type) {
        super(CmdId.UnlockTutorialGuideScRsp);
        this.setData(NativeTutorial4752.unlockGuide(groupId, type));
    }
}
