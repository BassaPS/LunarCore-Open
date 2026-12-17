package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(CmdId.RelicSmartWearGetPinRelicCsReq)
public class HandlerRelicSmartWearGetPinRelicCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int avatarId = NativePriorityS4752.parseUInt32Field(data, 15);
        var pins = session.getPlayer().getMiscSystemsManager().getSmartWearPins(avatarId);
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_RELIC_SMART_WEAR_GET_PIN_RELIC_SC_RSP,
                NativePriorityS4752.relicSmartWearGetPinRsp(0, avatarId, pins)));
    }
}
