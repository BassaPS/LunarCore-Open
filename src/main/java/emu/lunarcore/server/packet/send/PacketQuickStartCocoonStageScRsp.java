package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.proto.QuickStartCocoonStageScRspOuterClass.QuickStartCocoonStageScRsp;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeCocoon4752;

public class PacketQuickStartCocoonStageScRsp extends BasePacket {

    public PacketQuickStartCocoonStageScRsp(Battle battle) {
        this(battle, battle == null ? 0 : battle.getMappingInfoId());
    }

    public PacketQuickStartCocoonStageScRsp(Battle battle, int cocoonId) {
        super(CmdId.QuickStartCocoonStageScRsp);

        var data = QuickStartCocoonStageScRsp.newInstance();

        if (battle != null) {
            data.setBattleInfo(battle.toProto())
            .setCocoonId(cocoonId)
            .setWave(battle.getCocoonWave());
        } else {
            data.setRetcode(1);
        }

        this.setData(NativeCocoon4752.encode(data));
    }
}
