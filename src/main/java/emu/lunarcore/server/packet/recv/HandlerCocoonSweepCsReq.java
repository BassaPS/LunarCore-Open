package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.battle.NativeBattle4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeBattle4752.CMD_COCOON_SWEEP_CS_REQ)
public class HandlerCocoonSweepCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeBattle4752.parseCocoonSweep(data);
        var res = session.getServer().getBattleService().sweepCocoon(session.getPlayer(), req.id(), req.worldLevel());
        session.send(NativeBattle4752.packet(
                NativeBattle4752.CMD_COCOON_SWEEP_SC_RSP,
                NativeBattle4752.cocoonSweepRsp(res.retcode(), res.id(), res.multipleDropUsed(), res.baseDrops(), res.extraDrops())));
    }
}
