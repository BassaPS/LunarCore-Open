package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.battle.NativeBattle4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeBattle4752.CMD_ENTER_STAGE_CS_REQ)
public class HandlerEnterStageCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        String stopDesc = NativeBattle4752.parseEnterStageStopDesc(data);
        session.send(NativeBattle4752.packet(
                NativeBattle4752.CMD_ENTER_STAGE_SC_RSP,
                NativeBattle4752.enterStageRsp(0, stopDesc)));
    }
}
