package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeMission4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.Retcode;

@Opcodes(CmdId.AcceptMainMissionCsReq)
public class HandlerAcceptMainMissionCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int mainId = NativeMission4752.decodeAcceptMainMissionCsReq(data);
        boolean ok = session.getPlayer().getMissionManager().acceptMainMission(mainId);
        var packet = new BasePacket(CmdId.AcceptMainMissionScRsp);
        packet.setData(NativeMission4752.encodeAcceptMainMissionScRsp(mainId, ok ? 0 : Retcode.FAIL.getVal()));
        session.send(packet);
    }
}
