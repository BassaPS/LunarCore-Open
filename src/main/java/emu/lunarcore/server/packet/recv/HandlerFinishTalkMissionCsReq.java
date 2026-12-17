package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeMission4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.Retcode;

@Opcodes(CmdId.FinishTalkMissionCsReq)
public class HandlerFinishTalkMissionCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeMission4752.decodeFinishTalkMissionCsReq(data);
        boolean ok = session.getPlayer().getMissionManager().finishTalkSubMission(req.subMissionId());
        var packet = new BasePacket(CmdId.FinishTalkMissionScRsp);
        packet.setData(NativeMission4752.encodeFinishTalkMissionScRsp(req, ok ? 0 : Retcode.FAIL.getVal()));
        session.send(packet);
    }
}
