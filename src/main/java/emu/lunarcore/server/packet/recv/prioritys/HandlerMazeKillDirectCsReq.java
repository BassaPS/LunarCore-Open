package emu.lunarcore.server.packet.recv.prioritys;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import emu.lunarcore.game.inventory.ItemParamMap;
import emu.lunarcore.game.misc.NativePriorityS4752;
import emu.lunarcore.game.scene.entity.EntityMonster;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativePriorityS4752.CMD_MAZE_KILL_DIRECT_CS_REQ)
public class HandlerMazeKillDirectCsReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var player = session.getPlayer();
        var scene = player.getScene();
        var requestedIds = NativePriorityS4752.parseMazeKillDirectEntityIds(data);
        if (scene == null || requestedIds.isEmpty()) {
            session.send(NativePriorityS4752.packet(
                    NativePriorityS4752.CMD_MAZE_KILL_DIRECT_SC_RSP,
                    NativePriorityS4752.mazeKillDirectRsp(1, List.of())));
            return;
        }

        List<Integer> killedIds = new ArrayList<>();
        List<EntityMonster> killedMonsters = new ArrayList<>();
        ItemParamMap drops = new ItemParamMap();
        var seen = new LinkedHashSet<Integer>();

        for (int entityId : requestedIds) {
            if (entityId <= 0 || !seen.add(entityId)) continue;
            var entity = scene.getEntityById(entityId);
            if (!(entity instanceof EntityMonster monster)) continue;
            // Never allow instant-kill on FarmElement (Calyx / Cavern / Stagnant Shadow) or already dead entities.
            if (!monster.isAlive() || monster.isFarmElement()) continue;
            monster.calculateDrops(drops);
            scene.removeEntity(monster);
            killedIds.add(entityId);
            killedMonsters.add(monster);
        }

        if (!drops.isEmpty()) {
            player.getInventory().addItems(drops, true);
        }
        if (!killedMonsters.isEmpty() && player.getInstance() != null) {
            player.getInstance().onAdventureMonstersDefeated(killedMonsters);
        }

        session.send(NativePriorityS4752.packet(
                NativePriorityS4752.CMD_MAZE_KILL_DIRECT_SC_RSP,
                NativePriorityS4752.mazeKillDirectRsp(killedIds.isEmpty() ? 1 : 0, killedIds)));
    }
}
