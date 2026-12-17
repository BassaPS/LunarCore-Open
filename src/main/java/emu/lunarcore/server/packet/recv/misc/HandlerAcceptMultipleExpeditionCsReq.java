package emu.lunarcore.server.packet.recv.misc;

import emu.lunarcore.game.misc.NativeMisc4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeMisc4752.CMD_ACCEPT_MULTIPLE_EXPEDITION_CS_REQ)
public class HandlerAcceptMultipleExpeditionCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var ids = NativeMisc4752.parseAcceptMultipleExpeditionIds(data);
        var res = session.getPlayer().getMiscSystemsManager().acceptMultipleExpeditions(ids);
        session.send(NativeMisc4752.packet(NativeMisc4752.CMD_ACCEPT_MULTIPLE_EXPEDITION_SC_RSP, NativeMisc4752.acceptMultipleExpeditionRsp(0, res)));
    }
}
