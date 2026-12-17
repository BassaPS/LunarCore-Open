package emu.lunarcore.server.packet.recv;

import java.util.ArrayList;
import java.util.List;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import us.hebi.quickbuf.ProtoSource;

@Opcodes(CmdId.TakeOffRelicCsReq)
public class HandlerTakeOffRelicCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        // 4.7.52 TakeOffRelicCsReq (400): field 1 = repeated uint32 slot_list, field 15 = uint32 avatar_id
        int avatarId = 0;
        List<Integer> slots = new ArrayList<>();
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            for (int tag; (tag = in.readTag()) != 0;) {
                int f = tag >>> 3;
                int wt = tag & 7;
                if (f == 1 && wt == 0) {
                    slots.add(in.readUInt32());
                } else if (f == 1 && wt == 2) {
                    int lim = in.pushLimit(in.readLength());
                    while (!in.isAtEnd()) slots.add(in.readUInt32());
                    in.popLimit(lim);
                } else if (f == 15 && wt == 0) {
                    avatarId = in.readUInt32();
                } else if (!in.skipField(tag)) {
                    break;
                }
            }
        }

        if (avatarId > 0) {
            for (int slot : slots) {
                session.getPlayer().getInventory().unequipItem(avatarId, slot);
            }
        }

        // 4.7.52 TakeOffRelicScRsp (322): field 6 = retcode (0 = empty)
        session.send(CmdId.TakeOffRelicScRsp);
    }

}
