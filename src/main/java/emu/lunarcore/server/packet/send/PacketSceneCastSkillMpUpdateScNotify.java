package emu.lunarcore.server.packet.send;

import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeGameplay4752;

public class PacketSceneCastSkillMpUpdateScNotify extends BasePacket {

    public PacketSceneCastSkillMpUpdateScNotify(int attackedGroupId, int mp) {
        super(CmdId.SceneCastSkillMpUpdateScNotify);
        this.setData(NativeGameplay4752.encodeSceneCastSkillMpUpdateScNotify(attackedGroupId, mp));
    }
}
