package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.activity.NativeActivity4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(CmdId.GetRogueEndlessActivityDataCsReq)
public class HandlerGetRogueEndlessActivityDataCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var p = session.getPlayer().getActivityProgress();
        p.normalize();
        session.send(NativeActivity4752.packet(
                NativeActivity4752.CMD_GET_ROGUE_ENDLESS_DATA_SC_RSP,
                NativeActivity4752.getRogueEndlessDataRsp(0, p.rogueEndlessPoints, p.rogueEndlessClaimedLevels)));
    }
}
