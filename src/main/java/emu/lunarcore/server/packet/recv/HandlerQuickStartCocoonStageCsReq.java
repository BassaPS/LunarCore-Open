package emu.lunarcore.server.packet.recv;

import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.NativeCocoon4752;
import emu.lunarcore.server.packet.send.PacketQuickStartCocoonStageScRsp;

@Opcodes(CmdId.QuickStartCocoonStageCsReq)
public class HandlerQuickStartCocoonStageCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeCocoon4752.parse(data, true);
        
        Battle battle = session.getServer().getBattleService().startCocoon(
                session.getPlayer(),
                req.cocoonId(),
                req.worldLevel(),
                req.wave()
                );

        session.send(new PacketQuickStartCocoonStageScRsp(battle, req.cocoonId()));
    }

}
