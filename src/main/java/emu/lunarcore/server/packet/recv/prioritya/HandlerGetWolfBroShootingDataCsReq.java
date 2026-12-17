package emu.lunarcore.server.packet.recv.prioritya;

import emu.lunarcore.game.prioritya.NativePriorityA4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityA4752.CMD_GET_WOLF_BRO_SHOOTING_DATA_CS_REQ)
public class HandlerGetWolfBroShootingDataCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) {
        var entries = session.getPlayer().getPriorityAManager().getWolfBroData();
        session.send(NativePriorityA4752.packet(
                NativePriorityA4752.CMD_GET_GUN_PLAY_DATA_SC_RSP,
                NativePriorityA4752.getGunPlayDataRsp(0, entries)));
    }
}
