package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeCycleScore4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(CmdId.CycleScoreRewardGetDataCsReq)
public final class HandlerCycleScoreRewardGetDataCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) {
        var response = new BasePacket(CmdId.CycleScoreRewardGetDataScRsp);
        response.setData(NativeCycleScore4752.current());
        session.send(response);
    }
}
