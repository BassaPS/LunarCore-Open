package emu.lunarcore.server.packet.send;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import emu.lunarcore.data.GameData;
import emu.lunarcore.game.misc.MiscSystemsManager;
import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.proto.GetOfferingInfoScRspOuterClass.GetOfferingInfoScRsp;
import emu.lunarcore.proto.OfferingInfoOuterClass.OfferingInfo;
import emu.lunarcore.proto.OfferingStateOuterClass.OfferingState;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeInitialization4752;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.RepeatedInt;

public class PacketGetOfferingInfoScRsp extends BasePacket {

    public PacketGetOfferingInfoScRsp(RepeatedInt list) {
        this(list, null);
    }

    public PacketGetOfferingInfoScRsp(RepeatedInt list, emu.lunarcore.game.player.Player player) {
        super(CmdId.GetOfferingInfoScRsp);

        var data = GetOfferingInfoScRsp.newInstance();
        var grid = player == null ? null : emu.lunarcore.game.gridfight.GridFightCatalog.get();
        boolean requestedGrid = false;
        List<MiscSystemsManager.OfferingSnapshot> customOfferings = new ArrayList<>();

        for (int id : list) {
            var excel = GameData.getOfferingTypeExcelMap().get(id);

            if (excel == null) {
                // End packet if client sends an invalid offering so that we dont get spammed by malicious packets
                data.setRetcode(1);
                this.setData(NativeInitialization4752.encode(data));
                return;
            }
            if (grid != null && id == grid.offeringId) {
                requestedGrid = true;
                continue;
            }
            if (player != null && player.getMiscSystemsProgress().getOfferingProgressMap() != null
                    && player.getMiscSystemsProgress().getOfferingProgressMap().containsKey(id)) {
                customOfferings.add(player.getMiscSystemsManager().getOfferingSnapshot(id));
                continue;
            }

            var info = OfferingInfo.newInstance()
                    .setOfferingId(excel.getId())
                    .setOfferingLevel(excel.getMaxLevel())
                    .setOfferingState(OfferingState.OFFERING_STATE_OPEN);

            data.addOfferingInfoList(info);
        }

        byte[] encoded = NativeInitialization4752.encode(data);
        if (!customOfferings.isEmpty()) {
            encoded = appendCustomOfferings(encoded, customOfferings);
        }
        this.setData(requestedGrid
                ? emu.lunarcore.game.gridfight.GridFightOffering.appendResponse(encoded, player.getGridFightProgress(), grid)
                : encoded);
    }

    private static byte[] appendCustomOfferings(byte[] existing, List<MiscSystemsManager.OfferingSnapshot> snapshots) {
        var baos = new ByteArrayOutputStream();
        try {
            var out = ProtoSink.newInstance(baos);
            if (existing != null && existing.length > 0) out.writeRawBytes(existing);
            for (var snap : snapshots) {
                byte[] info = NativePriorityS4752.encodeOfferingInfo(snap);
                out.writeUInt32NoTag((14 << 3) | 2);
                out.writeUInt32NoTag(info.length);
                out.writeRawBytes(info);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to append custom offering info", e);
        }
        return baos.toByteArray();
    }
}
