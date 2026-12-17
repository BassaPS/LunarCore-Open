package emu.lunarcore.server.packet.recv.prioritys;

import java.util.ArrayList;
import java.util.List;

import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.game.scene.entity.EntitySummonUnit;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_DELETE_SUMMON_UNIT_CS_REQ)
public class HandlerDeleteSummonUnitCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var scene = session.getPlayer().getScene();
        var requestedIds = NativePriorityS4752.parseDeleteSummonUnitEntityIds(data);
        List<Integer> deleted = new ArrayList<>();
        if (scene != null) {
            for (int entityId : requestedIds) {
                var entity = scene.getEntityById(entityId);
                if (entity instanceof EntitySummonUnit) {
                    scene.removeEntity(entityId);
                    deleted.add(entityId);
                }
            }
            if (requestedIds.isEmpty() && scene.getPlayerSummon() != null) {
                int sid = scene.getPlayerSummon().getEntityId();
                scene.removeSummonUnit();
                if (sid > 0) deleted.add(sid);
            }
        }
        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_DELETE_SUMMON_UNIT_SC_RSP,
                NativePriorityS4752.deleteSummonUnitRsp(0, deleted)));
    }
}
