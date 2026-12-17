package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_TAKE_QUEST_OPTIONAL_REWARD_CS_REQ)
public class HandlerTakeQuestOptionalRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityS4752.parseTakeQuestOptionalRewardReq(data);
        var res = session.getPlayer().getActivityManager()
                .takeQuestOptionalReward(req.questId(), req.optionalIndex());
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_TAKE_QUEST_OPTIONAL_REWARD_SC_RSP,
                NativePriorityS4752.takeQuestOptionalRewardRsp(res.retcode(), res.questId(), res.rewards())));
    }
}
