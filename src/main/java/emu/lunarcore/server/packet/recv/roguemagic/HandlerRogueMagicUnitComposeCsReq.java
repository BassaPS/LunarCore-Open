package emu.lunarcore.server.packet.recv.roguemagic;

import emu.lunarcore.game.rogue.magic.NativeRogueMagic4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeRogueMagic4752.CMD_ROGUE_MAGIC_UNIT_COMPOSE_CS_REQ)
public class HandlerRogueMagicUnitComposeCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var unitIds = NativeRogueMagic4752.parseUIntListField(data, 1);
        int ret = session.getPlayer().getRogueMagicManager().composeUnits(unitIds);
        session.send(NativeRogueMagic4752.packet(
                NativeRogueMagic4752.CMD_ROGUE_MAGIC_UNIT_COMPOSE_SC_RSP,
                NativeRogueMagic4752.unitComposeRsp(ret)));
    }
}
