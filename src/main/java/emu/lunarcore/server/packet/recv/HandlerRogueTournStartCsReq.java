package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.RogueTournStartCsReq)
public final class HandlerRogueTournStartCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) throws Exception {
        var request = NativeRogueTourn4752.start(data);
        byte[] response = session.getPlayer().getRogueTournManager().start(request);
        var input = us.hebi.quickbuf.ProtoSource.newInstance(response);
        int retcode = 0;
        for (int tag; (tag = input.readTag()) != 0;) {
            if (tag == (6 << 3)) retcode = input.readUInt32();
            else input.skipField(tag);
        }
        emu.lunarcore.LunarCore.getLogger().debug("DU start uid={} area={} avatars={} response={} retcode={}",
                session.getPlayer().getUid(), request.area(), request.avatars(), CmdId.RogueTournStartScRsp, retcode);
        var packet = new BasePacket(CmdId.RogueTournStartScRsp);
        packet.setData(response);
        session.send(packet);
    }
}

