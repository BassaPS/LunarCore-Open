package emu.lunarcore.server.packet.recv.story;

import emu.lunarcore.game.mission.NativeStory4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeStory4752.CMD_LEAVE_RAID_CS_REQ)
public class HandlerLeaveRaidCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int raidId = NativeStory4752.parseUInt32(data, 10);
        var p = session.getPlayer().getMissionProgress();
        p.normalize();
        int rid = raidId > 0 ? raidId : p.activeRaidId;
        int wl = p.activeRaidWorldLevel > 0 ? p.activeRaidWorldLevel : session.getPlayer().getWorldLevel();
        if (rid > 0) p.finishedRaidIds.add(rid);
        p.activeRaidId = 0;
        session.getPlayer().save();
        session.send(NativeStory4752.packet(NativeStory4752.CMD_LEAVE_RAID_SC_RSP, NativeStory4752.leaveRaidRsp(0, rid, wl)));
    }
}
