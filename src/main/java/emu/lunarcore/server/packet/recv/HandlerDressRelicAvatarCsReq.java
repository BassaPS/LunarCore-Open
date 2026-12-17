package emu.lunarcore.server.packet.recv;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

@Opcodes(CmdId.DressRelicAvatarCsReq)
public class HandlerDressRelicAvatarCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        // 4.7.52 DressRelicAvatarCsReq (304):
        //   field 7 = repeated JEODEMHEBKC(field 8 = relic_unique_id, field 15 = slot)
        //   field 8 = uint32 avatar_id
        int avatarId = 0;
        List<Integer> relicUniqueIds = new ArrayList<>();
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            for (int tag; (tag = in.readTag()) != 0;) {
                int f = tag >>> 3;
                int wt = tag & 7;
                if (f == 7 && wt == 2) {
                    int lim = in.pushLimit(in.readLength());
                    int uid = 0;
                    for (int st; (st = in.readTag()) != 0;) {
                        if (st == (8 << 3)) uid = in.readUInt32();
                        else if (!in.skipField(st)) break;
                    }
                    in.popLimit(lim);
                    if (uid > 0) relicUniqueIds.add(uid);
                } else if (f == 8 && wt == 0) {
                    avatarId = in.readUInt32();
                } else if (!in.skipField(tag)) {
                    break;
                }
            }
        }

        if (avatarId > 0) {
            for (int relicUid : relicUniqueIds) {
                session.getPlayer().getInventory().equipItem(avatarId, relicUid);
            }
        }

        // 4.7.52 DressRelicAvatarScRsp (388): field 2 = avatar_id, field 9 = retcode
        var baos = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(baos);
        if (avatarId > 0) out.writeUInt32(2, avatarId);
        var rsp = new BasePacket(CmdId.DressRelicAvatarScRsp);
        rsp.setData(baos.toByteArray());
        session.send(rsp);
    }

}
