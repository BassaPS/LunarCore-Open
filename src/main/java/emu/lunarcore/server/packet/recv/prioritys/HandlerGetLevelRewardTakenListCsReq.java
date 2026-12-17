package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_GET_LEVEL_REWARD_TAKEN_LIST_CS_REQ)
public class HandlerGetLevelRewardTakenListCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) {
        var taken = session.getPlayer().getMiscSystemsManager().getTakenPlayerLevelRewards();
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_GET_LEVEL_REWARD_TAKEN_LIST_SC_RSP,
                NativePriorityS4752.getLevelRewardTakenListRsp(0, taken)));
    }
}
