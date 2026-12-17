package emu.lunarcore.server.packet.recv.misc;

import emu.lunarcore.game.misc.NativeMisc4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeMisc4752.CMD_TAKE_MULTIPLE_EXPEDITION_REWARD_CS_REQ)
public class HandlerTakeMultipleExpeditionRewardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var res = session.getPlayer().getMiscSystemsManager().takeMultipleExpeditionRewards();
        session.send(NativeMisc4752.packet(NativeMisc4752.CMD_TAKE_MULTIPLE_EXPEDITION_REWARD_SC_RSP, NativeMisc4752.takeMultipleExpeditionRewardRsp(0, res)));
    }
}
