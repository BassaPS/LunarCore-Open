package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_SET_PERSONAL_CARD_CS_REQ)
public class HandlerSetPersonalCardCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int cardId = NativePriorityA4752.parseUInt32(data, 1);
        int ret = session.getPlayer().getPriorityAManager().setPersonalCard(cardId);
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_SET_PERSONAL_CARD_SC_RSP,
                NativePriorityA4752.setPersonalCardRsp(ret, ret == 0 ? cardId : 0)));
    }
}
