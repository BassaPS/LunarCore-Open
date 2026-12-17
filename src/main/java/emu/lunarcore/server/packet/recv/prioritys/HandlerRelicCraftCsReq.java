package emu.lunarcore.server.packet.recv.prioritys;

import java.util.List;

import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.ItemComposeExcel;
import emu.lunarcore.data.excel.ItemComposeExcel.FormulaType;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import us.hebi.quickbuf.RepeatedInt;

@Opcodes(NativePriorityS4752.CMD_RELIC_CRAFT_CS_REQ)
public class HandlerRelicCraftCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativePriorityS4752.parseRelicCraftReq(data);
        ItemComposeExcel matched = null;
        for (var excel : GameData.getItemComposeExcelMap()) {
            if (excel != null && excel.getFormulaType() == FormulaType.SelectedRelic
                    && excel.getRelicList() != null && excel.getRelicList().contains(req.relicId())) {
                matched = excel;
                break;
            }
        }
        if (matched == null) {
            session.send(NativePriorityS4752.packet(
                    NativePriorityS4752.CMD_RELIC_CRAFT_SC_RSP,
                    NativePriorityS4752.relicCraftRsp(1, List.of(), List.of())));
            return;
        }
        RepeatedInt subs = RepeatedInt.newEmptyInstance();
        for (int sid : req.subAffixIds()) {
            subs.add(sid);
        }
        List<GameItem> crafted = session.getServer().getInventoryService().composeRelic(
                session.getPlayer(), matched.getId(), req.relicId(), 1, req.mainAffixId(), subs);
        int retcode = (crafted == null || crafted.isEmpty()) ? 1 : 0;
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_RELIC_CRAFT_SC_RSP,
                NativePriorityS4752.relicCraftRsp(retcode, crafted, List.of())));
    }
}
