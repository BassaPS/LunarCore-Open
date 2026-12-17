package emu.lunarcore.server.packet.recv.story;

import emu.lunarcore.game.mission.NativeStory4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeStory4752.CMD_TELEPORT_TO_MISSION_RESET_CS_REQ)
public class HandlerTeleportToMissionResetPointCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        session.send(NativeStory4752.packet(
                NativeStory4752.CMD_TELEPORT_TO_MISSION_RESET_SC_RSP,
                NativeStory4752.teleportMissionResetRsp(0, session.getPlayer())));
    }
}
