package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.NativeRogueSystems4752;
import emu.lunarcore.game.rogue.RogueSystemsService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.NONE)
public final class HandlerTakeEventHandbookRewardCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var ids = NativeRogueSystems4752.decodeRepeatedUint32(data, 13); byte[] out = RogueSystemsService.takeEventHandbookReward(session.getPlayer(), ids);
        var packet = new BasePacket(5638);
        packet.setData(out);
        session.send(packet);
    }
}
