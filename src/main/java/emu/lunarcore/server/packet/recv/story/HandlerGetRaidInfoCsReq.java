package emu.lunarcore.server.packet.recv.story;

import emu.lunarcore.game.mission.NativeStory4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeStory4752.CMD_GET_RAID_INFO_CS_REQ)
public class HandlerGetRaidInfoCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var p = session.getPlayer().getMissionProgress();
        p.normalize();
        session.send(NativeStory4752.packet(NativeStory4752.CMD_GET_RAID_INFO_SC_RSP, NativeStory4752.getRaidInfoRsp(0, p.finishedRaidIds)));
    }
}
