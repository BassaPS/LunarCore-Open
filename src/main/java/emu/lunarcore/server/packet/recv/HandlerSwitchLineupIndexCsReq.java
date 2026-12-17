package emu.lunarcore.server.packet.recv;

import emu.lunarcore.proto.SwitchLineupIndexCsReqOuterClass.SwitchLineupIndexCsReq;
import emu.lunarcore.proto.SwitchLineupIndexScRspOuterClass.SwitchLineupIndexScRsp;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.SwitchLineupIndexCsReq)
public final class HandlerSwitchLineupIndexCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int index = SwitchLineupIndexCsReq.parseFrom(data).getIndex();
        var manager = session.getPlayer().getLineupManager();
        boolean accepted = (index == manager.getCurrentIndex() && manager.getCurrentExtraIndex() == 0) || manager.switchLineup(index);
        var response = new BasePacket(CmdId.SwitchLineupIndexScRsp);
        response.setData(SwitchLineupIndexScRsp.newInstance().setIndex(index).setRetcode(accepted ? 0 : 1));
        session.send(response);
    }
}
