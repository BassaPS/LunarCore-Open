package emu.lunarcore.server.packet.recv.activity;

import emu.lunarcore.game.activity.NativeActivity4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeActivity4752.CMD_GET_FANTASTIC_STORY_DATA_CS_REQ)
public class HandlerGetFantasticStoryActivityDataCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int klId = NativeActivity4752.parseSingleUInt32(data, 11);
        session.send(NativeActivity4752.packet(
                NativeActivity4752.CMD_GET_FANTASTIC_STORY_DATA_SC_RSP,
                NativeActivity4752.getFantasticStoryDataRsp(0, klId)));
    }
}
