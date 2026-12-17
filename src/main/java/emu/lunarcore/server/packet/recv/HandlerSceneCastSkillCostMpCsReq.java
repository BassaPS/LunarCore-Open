package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeGameplay4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.send.PacketSceneCastSkillCostMpScRsp;
import emu.lunarcore.server.packet.send.PacketSceneCastSkillMpUpdateScNotify;
import emu.lunarcore.server.packet.send.PacketSyncLineupNotify;

@Opcodes(CmdId.SceneCastSkillCostMpCsReq)
public class HandlerSceneCastSkillCostMpCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeGameplay4752.parseSceneCastSkillCostMpCsReq(data);
        var player = session.getPlayer();
        var lineup = player.getCurrentLineup();
        if (lineup != null) {
            lineup.removeMp(1);
            player.markCostMpPaid(req.attackedGroupId());
            player.save();
            player.sendPacket(new PacketSceneCastSkillMpUpdateScNotify(req.attackedGroupId(), lineup.getMp()));
            player.sendPacket(new PacketSyncLineupNotify(lineup));
        }
        session.send(new PacketSceneCastSkillCostMpScRsp(req.attackedGroupId()));
    }
}
