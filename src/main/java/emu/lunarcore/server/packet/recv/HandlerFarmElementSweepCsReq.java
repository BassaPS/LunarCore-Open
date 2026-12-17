package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.battle.NativeBattle4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeBattle4752.CMD_FARM_ELEMENT_SWEEP_CS_REQ)
public class HandlerFarmElementSweepCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeBattle4752.parseFarmElementSweep(data);
        var res = session.getServer().getBattleService().sweepFarmElement(session.getPlayer(), req.id(), req.worldLevel());
        session.send(NativeBattle4752.packet(
                NativeBattle4752.CMD_FARM_ELEMENT_SWEEP_SC_RSP,
                NativeBattle4752.farmElementSweepRsp(res.retcode(), res.id(), res.baseDrops())));
    }
}
