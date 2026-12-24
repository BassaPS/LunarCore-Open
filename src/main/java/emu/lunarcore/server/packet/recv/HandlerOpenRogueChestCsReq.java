package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.game.rogue.NativeRogueImmersion4752;
import emu.lunarcore.game.rogue.RogueImmersionService;
import emu.lunarcore.server.packet.Retcode;
import emu.lunarcore.LunarCore;

/** Current native immersion request, with durable payment/relic receipts. */
@Opcodes(CmdId.OpenRogueChestCsReq)
public final class HandlerOpenRogueChestCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] data) {
        var response = new BasePacket(CmdId.OpenRogueChestScRsp);
        try {
            var request = NativeRogueImmersion4752.request(data);
            response.setData(RogueImmersionService.open(session.getPlayer(), request, session.getRequestPacketId(), session.getRequestIdentity()));
        } catch (java.io.IOException error) {
            response.setData(NativeRogueImmersion4752.result(Retcode.REQ_PARA_INVALID.getVal(), null));
        } catch (RuntimeException error) {
            LunarCore.getLogger().error("Immersion claim failed for uid={}", session.getPlayer().getUid(), error);
            response.setData(NativeRogueImmersion4752.result(Retcode.SERVER_INTERNAL_ERROR.getVal(), null));
        }
        session.send(response);
    }
}
