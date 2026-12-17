package emu.lunarcore.server.packet.recv.roguemagic;

import emu.lunarcore.game.rogue.magic.NativeRogueMagic4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeRogueMagic4752.CMD_ROGUE_MAGIC_ENTER_ROOM_CS_REQ)
public class HandlerRogueMagicEnterRoomCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeRogueMagic4752.parseEnterRoomReq(data);
        var player = session.getPlayer();
        int ret = player.getRogueMagicManager().enterRoom(req.curRoomId(), req.nextRoomId());
        session.send(NativeRogueMagic4752.packet(
                NativeRogueMagic4752.CMD_ROGUE_MAGIC_ENTER_ROOM_SC_RSP,
                NativeRogueMagic4752.enterRoomRsp(ret, player)));
    }
}
