package emu.lunarcore.server.packet.recv;

import emu.lunarcore.proto.EnterSceneCsReqOuterClass.EnterSceneCsReq;
import emu.lunarcore.game.rogue.RogueInstance;
import emu.lunarcore.game.rogue.tourn.RogueTournInstance;
import emu.lunarcore.game.gridfight.GridFightBattleInstance;
import emu.lunarcore.game.challenge.tierce.ChallengeTierceInstance;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.BasePacket;

@Opcodes(CmdId.EnterSceneCsReq)
public class HandlerEnterSceneCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = EnterSceneCsReq.parseFrom(data);

        var player = session.getPlayer();
        synchronized (player) {
            var instance = player.getInstance();
            if (instance instanceof RogueInstance || instance instanceof RogueTournInstance
                    || instance instanceof GridFightBattleInstance || instance instanceof ChallengeTierceInstance) {
                // These modes own their leave/room transitions. Ordinary warps cannot detach their saved run.
                // Native EnterSceneScRsp: uint32 retcode = 3, FEATURE_SWITCH_CLOSED = 9.
                var response = new BasePacket(CmdId.EnterSceneScRsp);
                response.setData(new byte[] {24, 9});
                session.send(response);
                return;
            }
            player.enterScene(req.getEntryId(), req.getTeleportId(), true);
            session.send(CmdId.EnterSceneScRsp);
        }
    }

}
