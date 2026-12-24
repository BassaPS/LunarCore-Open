package emu.lunarcore.server.packet.recv;

import emu.lunarcore.LunarCore;
import emu.lunarcore.game.rogue.NativeRogueImmersion4752;
import emu.lunarcore.game.rogue.RogueImmersionService;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.*;

@Opcodes(CmdId.ExchangeRogueRewardKeyCsReq)
public final class HandlerExchangeRogueRewardKeyCsReq extends PacketHandler {
    @Override public void handle(GameSession session, byte[] body) {
        var response = new BasePacket(CmdId.ExchangeRogueRewardKeyScRsp);
        try {
            response.setData(RogueImmersionService.exchange(session.getPlayer(), NativeRogueImmersion4752.exchangeRequest(body), session.getRequestPacketId(), session.getRequestIdentity()));
        } catch (java.io.IOException error) {
            response.setData(NativeRogueImmersion4752.exchangeResult(Retcode.REQ_PARA_INVALID.getVal(), 0));
        } catch (RuntimeException error) {
            LunarCore.getLogger().error("Immersion key exchange failed for uid={}", session.getPlayer().getUid(), error);
            response.setData(NativeRogueImmersion4752.exchangeResult(Retcode.SERVER_INTERNAL_ERROR.getVal(), 0));
        }
        session.send(response);
    }
}
