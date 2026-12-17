package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.Retcode;
import us.hebi.quickbuf.ProtoSink;

/** Quick-up final XP/refund semantics are unresolved; never consume inventory here. */
@Opcodes(CmdId.EquipmentQuickUpCsReq)
public final class HandlerEquipmentQuickUpCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int retcode = Retcode.FEATURE_SWITCH_CLOSED.getVal();
        byte[] body = new byte[ProtoSink.computeUInt32Size(15, retcode)];
        ProtoSink.newInstance(body).writeUInt32(15, retcode);
        BasePacket response = new BasePacket(CmdId.EquipmentQuickUpScRsp);
        response.setData(body);
        session.send(response);
    }
}
