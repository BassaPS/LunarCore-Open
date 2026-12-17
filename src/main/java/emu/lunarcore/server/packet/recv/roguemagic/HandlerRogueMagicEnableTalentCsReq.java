package emu.lunarcore.server.packet.recv.roguemagic;

import emu.lunarcore.game.rogue.magic.NativeRogueMagic4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeRogueMagic4752.CMD_ROGUE_MAGIC_ENABLE_TALENT_CS_REQ)
public class HandlerRogueMagicEnableTalentCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int talentId = NativeRogueMagic4752.parseEnableTalentReq(data);
        var player = session.getPlayer();
        int ret = player.getRogueMagicManager().enableTalent(talentId);
        session.send(NativeRogueMagic4752.packet(
                NativeRogueMagic4752.CMD_ROGUE_MAGIC_ENABLE_TALENT_SC_RSP,
                NativeRogueMagic4752.enableTalentRsp(ret, player.getRogueMagicManager().getProgress(), player)));
    }
}
