package emu.lunarcore.server.packet.recv.story;

import emu.lunarcore.game.mission.NativeStory4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeStory4752.CMD_SET_CLIENT_RAID_TARGET_COUNT_CS_REQ)
public class HandlerSetClientRaidTargetCountCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeStory4752.parseRaidTarget(data);
        var p = session.getPlayer().getMissionProgress();
        p.normalize();
        p.raidTargetProgress.put(req.targetId(), req.progress());
        session.getPlayer().save();
        session.send(NativeStory4752.packet(
                NativeStory4752.CMD_SET_CLIENT_RAID_TARGET_COUNT_SC_RSP,
                NativeStory4752.setClientRaidTargetCountRsp(0, req.targetId(), req.progress())));
    }
}
