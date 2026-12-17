package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.server.packet.NativeSceneStage4752;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;

public class PacketSceneEnterStageScRsp extends BasePacket {

    public PacketSceneEnterStageScRsp(Battle battle) {
        super(CmdId.SceneEnterStageScRsp);

        this.setData(NativeSceneStage4752.reply(battle==null?null:battle.toProto()));
    }
}
