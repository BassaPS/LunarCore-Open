package emu.lunarcore.server.packet.recv.prioritys;

import java.util.ArrayList;
import java.util.List;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_RELIC_SMART_WEAR_DELETE_PIN_RELIC_CS_REQ)
public class HandlerRelicSmartWearDeletePinRelicCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityS4752.parseSmartWearDeletePinReq(data);
        List<Integer> slotEnums = new ArrayList<>();
        for (var s : req.slots()) slotEnums.add(s.slotEnum());
        boolean ok = session.getPlayer().getMiscSystemsManager()
                .deleteSmartWearPins(req.avatarId(), req.deleteAll(), slotEnums);
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_RELIC_SMART_WEAR_DELETE_PIN_RELIC_SC_RSP,
                NativePriorityS4752.relicSmartWearDeletePinRsp(ok ? 0 : 1, req.avatarId(), req.slots())));
    }
}
