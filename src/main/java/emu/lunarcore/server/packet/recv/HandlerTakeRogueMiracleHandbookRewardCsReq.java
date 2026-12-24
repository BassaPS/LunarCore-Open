package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.NativeRogueSystems4752;
import emu.lunarcore.game.rogue.RogueSystemsService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.TakeRogueMiracleHandbookRewardCsReq)
public final class HandlerTakeRogueMiracleHandbookRewardCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var ids = NativeRogueSystems4752.decodeRepeatedUint32(data, 8); byte[] out = RogueSystemsService.takeMiracleHandbookReward(session.getPlayer(), ids);
        var packet = new BasePacket(CmdId.TakeRogueMiracleHandbookRewardScRsp);
        packet.setData(out);
        session.send(packet);
    }
}
