package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_EXCHANGE_STAMINA_CS_REQ)
public class HandlerExchangeStaminaCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) {
        var res = session.getPlayer().getMiscSystemsManager().exchangeStamina();
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_EXCHANGE_STAMINA_SC_RSP,
                NativePriorityS4752.exchangeStaminaRsp(
                        res.retcode(), res.costJade(), res.staminaAdded(),
                        res.exchangeTimes(), res.lastRecoverTime())));
    }
}
