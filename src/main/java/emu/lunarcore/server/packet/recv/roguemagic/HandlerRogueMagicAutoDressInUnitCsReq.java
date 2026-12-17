package emu.lunarcore.server.packet.recv.roguemagic;

import emu.lunarcore.game.rogue.magic.NativeRogueMagic4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeRogueMagic4752.CMD_ROGUE_MAGIC_AUTO_DRESS_IN_UNIT_CS_REQ)
public class HandlerRogueMagicAutoDressInUnitCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var unitIds = NativeRogueMagic4752.parseUIntListField(data, 15);
        int ret = session.getPlayer().getRogueMagicManager().autoDressInUnits(unitIds);
        session.send(NativeRogueMagic4752.packet(
                NativeRogueMagic4752.CMD_ROGUE_MAGIC_AUTO_DRESS_IN_UNIT_SC_RSP,
                NativeRogueMagic4752.autoDressInUnitRsp(ret)));
    }
}
