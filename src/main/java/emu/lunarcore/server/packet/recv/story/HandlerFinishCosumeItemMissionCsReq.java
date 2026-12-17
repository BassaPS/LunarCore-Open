package emu.lunarcore.server.packet.recv.story;

import emu.lunarcore.game.mission.NativeStory4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeStory4752.CMD_FINISH_CONSUME_ITEM_MISSION_CS_REQ)
public class HandlerFinishCosumeItemMissionCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int subId = NativeStory4752.parseUInt32(data, 9);
        var p = session.getPlayer().getMissionProgress();
        p.normalize();
        if (subId > 0) {
            p.finishedSubMissionIds.add(subId);
            session.getPlayer().save();
        }
        session.send(NativeStory4752.packet(
                NativeStory4752.CMD_FINISH_CONSUME_ITEM_MISSION_SC_RSP,
                NativeStory4752.finishConsumeItemMissionRsp(0, subId)));
    }
}
