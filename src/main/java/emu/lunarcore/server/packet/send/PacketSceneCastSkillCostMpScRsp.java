package emu.lunarcore.server.packet.send;

import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeGameplay4752;

public class PacketSceneCastSkillCostMpScRsp extends BasePacket {

    public PacketSceneCastSkillCostMpScRsp(int attackedGroupId) {
        super(CmdId.SceneCastSkillCostMpScRsp);
        this.setData(NativeGameplay4752.encodeSceneCastSkillCostMpScRsp(0, attackedGroupId));
    }
}
