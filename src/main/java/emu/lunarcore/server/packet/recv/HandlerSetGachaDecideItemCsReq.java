package emu.lunarcore.server.packet.recv;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import emu.lunarcore.game.gacha.GachaService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.util.Utils;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/**
 * Handles SetGachaDecideItemCsReq (4.8.51: 1903) -> SetGachaDecideItemScRsp (4.8.51: 1942):
 * Celestial Invitation 7-character 5-star non-featured loss pool customization.
 */
@Opcodes(CmdId.SetGachaDecideItemCsReq)
public class HandlerSetGachaDecideItemCsReq extends PacketHandler {
    public static final int CMD_SET_GACHA_DECIDE_ITEM_SC_RSP = CmdId.SetGachaDecideItemScRsp;

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        // 4.8.51 SetGachaDecideItemCsReq (1903): 3=group_id(GFANBHAEKOK), 11=loss_list(OJNEFBJHCCK), 15=gacha_type(BJINICFKGNE)
        var in = ProtoSource.newInstance(data);
        List<Integer> requested = new ArrayList<>();
        int gachaType = 0;
        int groupId = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3;
            int wt = tag & 7;
            if (f == 11) {
                if (wt == 0) requested.add(in.readUInt32());
                else if (wt == 2) {
                    int len = in.readLength();
                    int lim = in.pushLimit(len);
                    while (!in.isAtEnd()) requested.add(in.readUInt32());
                    in.popLimit(lim);
                }
            } else if (f == 15 && wt == 0) {
                gachaType = in.readUInt32();
            } else if (f == 3 && wt == 0) {
                groupId = in.readUInt32();
            } else if (!in.skipField(tag)) {
                break;
            }
        }

        // Validate unique 7 characters from eligible Celestial Invitation pool
        Set<Integer> valid = new LinkedHashSet<>();
        for (int id : requested) {
            if (Utils.arrayContains(GachaService.CELESTIAL_INVITATION_POOL, id)) {
                valid.add(id);
            }
        }

        int retcode = 0;
        List<Integer> savedPool;
        if (valid.size() == 7) {
            savedPool = new ArrayList<>(valid);
            session.getPlayer().getGachaInfo().setCustomLossPool(savedPool);
            session.getPlayer().save();
        } else {
            retcode = 1;
            savedPool = session.getPlayer().getGachaInfo().getCustomLossPool();
        }

        byte[] body = encodeRsp(retcode, groupId, gachaType, savedPool);
        session.send(new BasePacket(CMD_SET_GACHA_DECIDE_ITEM_SC_RSP) { { setData(body); } });
    }

    public static byte[] encodeRsp(int retcode, int groupId, int gachaType, List<Integer> pool) {
        // 4.8.51 SetGachaDecideItemScRsp (1942): 4=NEIMLKNMDBM, 12=retcode
        var baos = new ByteArrayOutputStream();
        try {
            var out = ProtoSink.newInstance(baos);
            if (retcode != 0) out.writeUInt32(12, retcode);
            var childOut = new ByteArrayOutputStream();
            var c = ProtoSink.newInstance(childOut);
            if (groupId > 0) c.writeUInt32(8, groupId);
            if (gachaType > 0) c.writeUInt32(9, gachaType);
            for (int id : pool) c.writeUInt32(15, id);
            byte[] cb = childOut.toByteArray();
            out.writeUInt32NoTag((4 << 3) | 2);
            out.writeUInt32NoTag(cb.length);
            out.writeRawBytes(cb);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to encode SetGachaDecideItemScRsp", e);
        }
        return baos.toByteArray();
    }
}
