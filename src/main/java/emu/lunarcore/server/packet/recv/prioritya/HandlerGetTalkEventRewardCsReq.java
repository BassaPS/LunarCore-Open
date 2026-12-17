package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_GET_TALK_EVENT_REWARD_CS_REQ)
public class HandlerGetTalkEventRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int talkEventId = NativePriorityA4752.parseUInt32(data, 11);
        var res = session.getPlayer().getPriorityAManager().takeTalkEventReward(talkEventId);
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_TAKE_TALK_REWARD_SC_RSP,
                NativePriorityA4752.takeTalkRewardRsp(res.retcode(), res.talkEventId(), res.rewards())));
    }
}
