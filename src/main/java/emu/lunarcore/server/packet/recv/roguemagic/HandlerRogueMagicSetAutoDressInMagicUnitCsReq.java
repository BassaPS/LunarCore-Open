package emu.lunarcore.server.packet.recv.roguemagic;

import emu.lunarcore.game.rogue.magic.NativeRogueMagic4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeRogueMagic4752.CMD_ROGUE_MAGIC_SET_AUTO_DRESS_CS_REQ)
public class HandlerRogueMagicSetAutoDressInMagicUnitCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        boolean enabled = NativeRogueMagic4752.parseSetAutoDressReq(data);
        boolean state = session.getPlayer().getRogueMagicManager().setAutoDressInUnit(enabled);
        session.send(NativeRogueMagic4752.packet(
                NativeRogueMagic4752.CMD_ROGUE_MAGIC_SET_AUTO_DRESS_SC_RSP,
                NativeRogueMagic4752.setAutoDressRsp(0, state)));
    }
}
