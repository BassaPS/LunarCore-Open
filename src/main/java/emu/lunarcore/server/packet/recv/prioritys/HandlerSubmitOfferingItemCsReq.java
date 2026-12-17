package emu.lunarcore.server.packet.recv.prioritys;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_SUBMIT_OFFERING_ITEM_CS_REQ)
public class HandlerSubmitOfferingItemCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityS4752.parseSubmitOfferingReq(data);
        // Field 10 in SubmitOfferingItemCsReq is interacted_prop_entity_id (not item count);
        // HSR offering submission submits available items up to cap.
        var res = session.getPlayer().getMiscSystemsManager().submitOfferingItem(req.offeringId(), 0);
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_SUBMIT_OFFERING_ITEM_SC_RSP,
                NativePriorityS4752.submitOfferingItemRsp(res.retcode(), res.snapshot())));
    }
}
