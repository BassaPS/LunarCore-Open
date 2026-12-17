package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_CHANGE_SCRIPT_EMOTION_CS_REQ)
public class HandlerChangeScriptEmotionCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityS4752.parseChangeScriptEmotionReq(data);
        var res = session.getPlayer().getMiscSystemsManager()
                .changeHeartDialEmotion(req.scriptId(), req.targetEmotion());
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_CHANGE_SCRIPT_EMOTION_SC_RSP,
                NativePriorityS4752.changeScriptEmotionRsp(res.retcode(), res.scriptId(), res.emotionType())));
    }
}
