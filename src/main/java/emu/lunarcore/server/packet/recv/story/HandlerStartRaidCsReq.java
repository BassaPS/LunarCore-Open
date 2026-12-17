package emu.lunarcore.server.packet.recv.story;

import emu.lunarcore.game.mission.NativeStory4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeStory4752.CMD_START_RAID_CS_REQ)
public class HandlerStartRaidCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeStory4752.parseStartRaid(data);
        var p = session.getPlayer().getMissionProgress();
        p.normalize();
        p.activeRaidId = req.raidId();
        p.activeRaidWorldLevel = req.worldLevel() > 0 ? req.worldLevel() : session.getPlayer().getWorldLevel();
        session.getPlayer().save();
        session.send(NativeStory4752.packet(
                NativeStory4752.CMD_START_RAID_SC_RSP,
                NativeStory4752.startRaidRsp(0, p.activeRaidId, p.activeRaidWorldLevel, session.getPlayer())));
    }
}
