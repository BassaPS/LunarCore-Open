package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.proto.StartCocoonStageScRspOuterClass.StartCocoonStageScRsp;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeCocoon4752;

public class PacketStartCocoonStageScRsp extends BasePacket {

    public PacketStartCocoonStageScRsp(Battle battle) {
        this(battle, battle == null ? 0 : battle.getMappingInfoId(), 0);
    }

    public PacketStartCocoonStageScRsp(Battle battle, int cocoonId, int propEntityId) {
        super(CmdId.StartCocoonStageScRsp);

        var data = StartCocoonStageScRsp.newInstance();

        if (battle != null) {
            data.setBattleInfo(battle.toProto())
            .setCocoonId(cocoonId)
            .setPropEntityId(propEntityId)
            .setWave(battle.getCocoonWave());
        } else {
            data.setRetcode(1);
        }


        this.setData(NativeCocoon4752.encode(data));
    }
}
