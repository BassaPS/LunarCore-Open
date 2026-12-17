package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_TAKE_ALL_BP_REWARD_CS_REQ)
public class HandlerTakeAllBpRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var optionalByLevel = NativePriorityA4752.parseTakeAllBpRewardOptional(data);
        var res = session.getPlayer().getPriorityAManager().takeAllBpRewards(optionalByLevel);
        if (res.retcode() == 0) {
            session.send(NativePriorityA4752.packet(
                    NativePriorityA4752.CMD_BATTLE_PASS_INFO_NOTIFY,
                    NativePriorityA4752.battlePassInfoNotify(session.getPlayer())));
        }
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_TAKE_ALL_BP_REWARD_SC_RSP,
                NativePriorityA4752.takeAllBpRewardRsp(res.retcode(), res.rewards())));
    }
}
