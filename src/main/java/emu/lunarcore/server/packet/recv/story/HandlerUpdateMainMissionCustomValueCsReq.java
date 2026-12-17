package emu.lunarcore.server.packet.recv.story;

import java.util.LinkedHashMap;

import emu.lunarcore.game.mission.NativeStory4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeStory4752.CMD_UPDATE_MAIN_MISSION_CUSTOM_VAL_CS_REQ)
public class HandlerUpdateMainMissionCustomValueCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeStory4752.parseUpdateCustomValue(data);
        var p = session.getPlayer().getMissionProgress();
        p.normalize();
        var map = p.mainMissionCustomValues.computeIfAbsent(req.mainMissionId(), k -> new LinkedHashMap<>());
        map.put(req.customStr() == null ? "" : req.customStr(), req.value());
        session.getPlayer().save();
        session.send(NativeStory4752.packet(
                NativeStory4752.CMD_UPDATE_MAIN_MISSION_CUSTOM_VAL_SC_RSP,
                NativeStory4752.updateCustomValueRsp(0, req.mainMissionId(), map)));
    }
}
