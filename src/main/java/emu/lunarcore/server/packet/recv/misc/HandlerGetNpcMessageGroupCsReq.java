package emu.lunarcore.server.packet.recv.misc;

import emu.lunarcore.game.misc.NativeMisc4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeMisc4752.CMD_GET_NPC_MESSAGE_GROUP_CS_REQ)
public class HandlerGetNpcMessageGroupCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        session.send(NativeMisc4752.packet(NativeMisc4752.CMD_GET_NPC_MESSAGE_GROUP_SC_RSP, NativeMisc4752.getNpcMessageGroupRsp(0)));
    }
}
