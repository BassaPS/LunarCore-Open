package emu.lunarcore.server.packet.recv.roguemagic;

import emu.lunarcore.game.rogue.magic.NativeRogueMagic4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeRogueMagic4752.CMD_ROGUE_MAGIC_SETTLE_CS_REQ)
public class HandlerRogueMagicSettleCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) {
        var player = session.getPlayer();
        var res = player.getRogueMagicManager().settleRun();
        session.send(NativeRogueMagic4752.packet(
                NativeRogueMagic4752.CMD_ROGUE_MAGIC_SETTLE_SC_RSP,
                NativeRogueMagic4752.settleRsp(res, player)));
    }
}
