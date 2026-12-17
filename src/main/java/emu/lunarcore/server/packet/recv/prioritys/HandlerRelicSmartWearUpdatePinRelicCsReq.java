package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_RELIC_SMART_WEAR_UPDATE_PIN_RELIC_CS_REQ)
public class HandlerRelicSmartWearUpdatePinRelicCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityS4752.parseSmartWearUpdatePinReq(data);
        var pin = session.getPlayer().getMiscSystemsManager().updateSmartWearPin(
                req.avatarId(), req.slot().slotEnum(), req.slot().setIds(), req.slot().mainAffixIds(), req.relicUids());
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_RELIC_SMART_WEAR_UPDATE_PIN_RELIC_SC_RSP,
                NativePriorityS4752.relicSmartWearUpdatePinRsp(pin == null ? 1 : 0, pin)));
    }
}
