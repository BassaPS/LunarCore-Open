package emu.lunarcore.server.packet.recv.roguemagic;

import emu.lunarcore.game.rogue.magic.NativeRogueMagic4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeRogueMagic4752.CMD_ROGUE_MAGIC_GET_MISC_REAL_TIME_DATA_CS_REQ)
public class HandlerRogueMagicGetMiscRealTimeDataCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) {
        var p = session.getPlayer().getRogueMagicManager().getProgress();
        session.send(NativeRogueMagic4752.packet(
                NativeRogueMagic4752.CMD_ROGUE_MAGIC_GET_MISC_REAL_TIME_DATA_SC_RSP,
                NativeRogueMagic4752.getMiscRealTimeDataRsp(0, p)));
    }
}
