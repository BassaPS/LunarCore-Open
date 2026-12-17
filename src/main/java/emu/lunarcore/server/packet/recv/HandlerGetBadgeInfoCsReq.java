package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.prioritya.PriorityAGameData;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.NativeGameplay4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeGameplay4752.CMD_GET_BADGE_INFO_CS_REQ)
public class HandlerGetBadgeInfoCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var badges = PriorityAGameData.get().validBadgeIds();
        var rsp = new BasePacket(NativeGameplay4752.CMD_GET_BADGE_INFO_SC_RSP);
        rsp.setData(NativeGameplay4752.encodeGetBadgeInfoScRsp(0, badges));
        session.send(rsp);
    }
}
