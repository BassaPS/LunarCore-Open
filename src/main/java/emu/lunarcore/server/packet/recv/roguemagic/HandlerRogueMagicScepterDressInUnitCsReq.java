package emu.lunarcore.server.packet.recv.roguemagic;

import emu.lunarcore.game.rogue.magic.NativeRogueMagic4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeRogueMagic4752.CMD_ROGUE_MAGIC_SCEPTER_DRESS_IN_UNIT_CS_REQ)
public class HandlerRogueMagicScepterDressInUnitCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeRogueMagic4752.parseDressInUnitReq(data);
        int ret = session.getPlayer().getRogueMagicManager()
                .dressInUnit(req.scepterId(), req.unitId(), req.slotId());
        session.send(NativeRogueMagic4752.packet(
                NativeRogueMagic4752.CMD_ROGUE_MAGIC_SCEPTER_DRESS_IN_UNIT_SC_RSP,
                NativeRogueMagic4752.dressInUnitRsp(ret)));
    }
}
