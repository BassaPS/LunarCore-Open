package emu.lunarcore.server.packet.recv.roguemagic;

import emu.lunarcore.game.rogue.magic.NativeRogueMagic4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeRogueMagic4752.CMD_ROGUE_MAGIC_REVIVE_AVATAR_CS_REQ)
public class HandlerRogueMagicReviveAvatarCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var avatarIds = NativeRogueMagic4752.parseReviveAvatarIds(data);
        int ret = session.getPlayer().getRogueMagicManager().reviveAvatars(avatarIds);
        session.send(NativeRogueMagic4752.packet(
                NativeRogueMagic4752.CMD_ROGUE_MAGIC_REVIVE_AVATAR_SC_RSP,
                NativeRogueMagic4752.reviveAvatarRsp(ret)));
    }
}
