package emu.lunarcore.server.packet.recv.roguemagic;

import emu.lunarcore.game.rogue.magic.NativeRogueMagic4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeRogueMagic4752.CMD_ROGUE_MAGIC_LEAVE_CS_REQ)
public class HandlerRogueMagicLeaveCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) {
        var player = session.getPlayer();
        int ret = player.getRogueMagicManager().leaveRun();
        session.send(NativeRogueMagic4752.packet(
                NativeRogueMagic4752.CMD_ROGUE_MAGIC_LEAVE_SC_RSP,
                NativeRogueMagic4752.leaveRsp(ret, player)));
    }
}
