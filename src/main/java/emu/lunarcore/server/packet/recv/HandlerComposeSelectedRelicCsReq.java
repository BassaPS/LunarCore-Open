package emu.lunarcore.server.packet.recv;

import java.util.List;

import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeGameplay4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.send.PacketComposeSelectedRelicScRsp;

@Opcodes(CmdId.ComposeSelectedRelicCsReq)
public class HandlerComposeSelectedRelicCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeGameplay4752.parseComposeSelectedRelicCsReq(data);

        List<GameItem> returnList = session.getServer().getInventoryService().composeRelic(
                session.getPlayer(),
                req.composeId(),
                req.composeRelicId(),
                req.count(),
                req.mainAffixId(),
                req.subAffixIds()
        );

        int retcode = (returnList != null && !returnList.isEmpty()) ? 0 : 1;
        session.send(new PacketComposeSelectedRelicScRsp(retcode, req.composeId(), returnList));
        if (retcode == 0) {
            session.getPlayer().getActivityManager().addDailyActivePointAndNotify(100);
        }
    }
}
