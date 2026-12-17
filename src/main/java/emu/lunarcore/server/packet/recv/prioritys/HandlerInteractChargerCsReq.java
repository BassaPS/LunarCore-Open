package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_INTERACT_CHARGER_CS_REQ)
public class HandlerInteractChargerCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        byte[] chargerInfo = NativePriorityS4752.extractRawMessageField(data, 11);
        int energy = session.getPlayer().getMiscSystemsManager().rechargeMapRotationEnergy();
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_INTERACT_CHARGER_SC_RSP,
                NativePriorityS4752.interactChargerRsp(0, chargerInfo, energy, 4)));
    }
}
