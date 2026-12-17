package emu.lunarcore.server.packet.recv.story;

import emu.lunarcore.game.mission.NativeStory4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeStory4752.CMD_FINISH_FIRST_TALK_NPC_CS_REQ)
public class HandlerFinishFirstTalkNpcCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int npcId = NativeStory4752.parseUInt32(data, 13);
        var p = session.getPlayer().getMissionProgress();
        p.normalize();
        if (npcId > 0 && p.finishedFirstTalkNpcIds.add(npcId)) {
            session.getPlayer().save();
        }
        session.send(NativeStory4752.packet(NativeStory4752.CMD_FINISH_FIRST_TALK_NPC_SC_RSP, NativeStory4752.finishFirstTalkNpcRsp(0, npcId)));
    }
}
