package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.rogue.magic.NativeRogueMagic4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(CmdId.RogueMagicQueryCsReq)
public class HandlerRogueMagicQueryCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) {
        var player = session.getPlayer();
        var progress = player.getRogueMagicManager().getProgress();
        session.send(NativeRogueMagic4752.packet(
                NativeRogueMagic4752.CMD_ROGUE_MAGIC_QUERY_SC_RSP,
                NativeRogueMagic4752.queryRsp(0, progress, player)));
    }
}
