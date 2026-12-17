package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.proto.ItemListOuterClass.ItemList;
import emu.lunarcore.proto.PVEBattleResultCsReqOuterClass.PVEBattleResultCsReq;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeBattleResult4752;

public class PacketPVEBattleResultScRsp extends BasePacket {

    public PacketPVEBattleResultScRsp() {
        super(CmdId.PVEBattleResultScRsp);

        this.setData(NativeBattleResult4752.encodeFailure());
    }

    public PacketPVEBattleResultScRsp(PVEBattleResultCsReq req, Battle battle) {
        super(CmdId.PVEBattleResultScRsp);

        // Item drop list data
        ItemList dropData = ItemList.newInstance();

        for (GameItem drop : battle.getDrops()) {
            dropData.addItemList(drop.toProto());
        }

        // Battle result
        byte[] data = NativeBattleResult4752.encodeSuccess(
                dropData, req.getBattleId(), req.getStageId(), req.getEndStatus().getNumber());

        // Set these
        this.setData(data);
    }
}
