package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_FINISH_EMOTION_DIALOGUE_CS_REQ)
public class HandlerFinishEmotionDialoguePerformanceCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityS4752.parseFinishEmotionDialogueReq(data);
        var res = session.getPlayer().getMiscSystemsManager()
                .finishHeartDialDialogue(req.scriptId(), req.dialogueId());
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_FINISH_EMOTION_DIALOGUE_SC_RSP,
                NativePriorityS4752.finishEmotionDialogueRsp(
                        res.retcode(), res.scriptId(), res.dialogueId(), res.rewards())));
    }
}
