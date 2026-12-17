package emu.lunarcore.server.packet.recv.story;

import emu.lunarcore.game.mission.NativeStory4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeStory4752.CMD_UPDATE_TRACK_MAIN_MISSION_CS_REQ)
public class HandlerUpdateTrackMainMissionCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeStory4752.parseTrackMission(data);
        var p = session.getPlayer().getMissionProgress();
        p.normalize();
        int prev = p.trackMissionId;
        int next = req.targetId() > 0 ? req.targetId() : req.trackId();
        p.trackMissionId = next;
        session.getPlayer().save();
        session.send(NativeStory4752.packet(
                NativeStory4752.CMD_UPDATE_TRACK_MAIN_MISSION_SC_RSP,
                NativeStory4752.updateTrackMissionRsp(0, prev, next)));
    }
}
