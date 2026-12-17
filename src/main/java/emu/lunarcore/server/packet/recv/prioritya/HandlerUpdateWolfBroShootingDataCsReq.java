package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_UPDATE_WOLF_BRO_SHOOTING_DATA_CS_REQ)
public class HandlerUpdateWolfBroShootingDataCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityA4752.parseUpdateWolfBroReq(data);
        var entry = session.getPlayer().getPriorityAManager()
                .updateWolfBroData(req.groupId(), req.level(), req.score(), req.cleared());
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_UPDATE_GUN_PLAY_DATA_SC_RSP,
                NativePriorityA4752.updateGunPlayDataRsp(entry == null ? 1 : 0, entry)));
    }
}
