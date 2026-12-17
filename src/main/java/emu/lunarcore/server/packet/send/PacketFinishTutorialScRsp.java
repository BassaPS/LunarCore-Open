package emu.lunarcore.server.packet.send;

import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeTutorial4752;

public class PacketFinishTutorialScRsp extends BasePacket {
    public PacketFinishTutorialScRsp(int tutorialId) {
        super(CmdId.FinishTutorialScRsp);
        this.setData(NativeTutorial4752.finishTutorial(tutorialId));
    }
}
