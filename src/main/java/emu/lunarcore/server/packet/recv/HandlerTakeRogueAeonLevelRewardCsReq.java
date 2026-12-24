package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.NativeRogueSystems4752;
import emu.lunarcore.game.rogue.RogueSystemsService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.TakeRogueAeonLevelRewardCsReq)
public final class HandlerTakeRogueAeonLevelRewardCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var r = NativeRogueSystems4752.decodeTakeAeonRewardReq(data); byte[] out = RogueSystemsService.takeAeonLevelReward(session.getPlayer(), r.aeonId(), r.level());
        var packet = new BasePacket(CmdId.TakeRogueAeonLevelRewardScRsp);
        packet.setData(out);
        session.send(packet);
    }
}
