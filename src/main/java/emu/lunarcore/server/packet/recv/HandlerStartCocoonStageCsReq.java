package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.NativeCocoon4752;
import emu.lunarcore.server.packet.send.PacketStartCocoonStageScRsp;

@Opcodes(CmdId.StartCocoonStageCsReq)
public class HandlerStartCocoonStageCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeCocoon4752.parse(data, false);

        Battle battle = session.getServer().getBattleService().startCocoon(
                session.getPlayer(),
                req.cocoonId(),
                req.worldLevel(),
                req.wave()
                );

        session.send(new PacketStartCocoonStageScRsp(battle, req.cocoonId(), req.propEntityId()));
    }

}
