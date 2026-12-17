package emu.lunarcore.game.rogue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import emu.lunarcore.GameConstants;
import emu.lunarcore.game.enums.PropType;
import emu.lunarcore.game.enums.PropState;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.inventory.tabs.InventoryTabType;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.scene.entity.EntityProp;
import emu.lunarcore.proto.rogue4752.RogueProtocol4752.*;
import emu.lunarcore.server.packet.Retcode;
import emu.lunarcore.server.packet.send.PacketPlayerSyncScNotify;
import emu.lunarcore.server.packet.send.PacketSceneGroupRefreshScNotify;
import emu.lunarcore.server.packet.send.PacketStaminaInfoScNotify;

/** Run-local chest eligibility; durable player intent precedes every inventory document. */
public final class RogueImmersionService {
    private RogueImmersionService() {}
    private static boolean chest(EntityProp prop) { return prop != null && prop.getPropType() == PropType.PROP_ROGUE_REWARD_OBJECT; }
    public static Integer remaining(Player player, EntityProp prop) {
        if (!chest(prop)) return null;
        var instance = player.getInstance(RogueInstance.class); var scene = prop.getScene();
        if (instance == null || scene == null || !instance.owns(scene.getPlaneId(), scene.getFloorId())) return null;
        var run = instance.getRun(); var room = run.currentRoom(); var row = instance.roomData();
        if (row == null || room == null || (row.GroupID != prop.getGroupId() && !row.GroupWithContent.containsKey(prop.getGroupId()))) return 0;
        if (!run.active || run.status != 1 || !room.cleared || room.skipped || !RogueImmersionPolicy.supports(run.areaId)) return 0;
        int capacity = RogueImmersionPolicy.roomCapacity(row.RogueRoomType); int roomUsed = 0, runUsed = 0;
        var claims = player.getRogueProgress().immersionClaims;
        if (run.immersionId != null && claims != null) for (var claim : claims) if (run.immersionId.equals(claim.runId)) {
            runUsed++; if (claim.siteId == room.siteId) roomUsed++;
        }
        return Math.max(0, Math.min(capacity - roomUsed, RogueImmersionPolicy.maxRunClaims() - runUsed));
    }
    public static void refresh(Player player) {
        var scene = player.getScene(); if (scene == null) return;
        for (var prop : scene.getEntities(EntityProp.class)) if (remaining(player, prop) != null) {
            prepare(prop);
            player.sendPacket(new PacketSceneGroupRefreshScNotify(scene, prop, null));
        }
    }
    /** Primary GachaMachine graph enables interaction in Open and runs out in Closed. */
    public static void prepare(EntityProp prop) {
        var player = prop.getScene().getPlayer(); var count = remaining(player, prop);
        if (count == null) return;
        var room = player.getInstance(RogueInstance.class).getRun().currentRoom();
        prop.setState(count > 0 ? PropState.Open : room != null && room.cleared ? PropState.Closed : PropState.Locked, false);
    }
    public static void syncKeys(Player player) {
        player.sendPacket(NativeRogue4752.packet(1828, SyncRogueVirtualItemInfoScNotify.newInstance()
                .setNIKDPODBIEF(NativeRogue4752.virtualItems(player.getRogueProgress()))));
    }
    public static byte[] open(Player player, NativeRogueImmersion4752.Request request, int packetId, String connectionId) {
        synchronized (player) {
            recover(player, true);
            var progress = player.getRogueProgress();
            if (progress.immersionClaims != null) for (var claim : progress.immersionClaims)
                if (connectionId.equals(claim.connectionId) && packetId == claim.packetId) {
                    if (claim.entityId != request.entityId() || claim.useKey == request.useStamina()) return error(Retcode.REQ_PARA_INVALID);
                    return NativeRogueImmersion4752.result(0, claim);
                }
            var scene = player.getScene(); var entity = scene == null ? null : scene.getEntityById(request.entityId());
            if (!(entity instanceof EntityProp prop) || !chest(prop)) return error(Retcode.REQ_PARA_INVALID);
            var instance = player.getInstance(RogueInstance.class); var count = remaining(player, prop);
            if (instance == null || count == null || count <= 0 || player.isInBattle() || instance.getRun().pending()) return error(Retcode.ROGUE_STATUS_NOT_MATCH);
            if (request.useStamina() && player.getStamina() < RogueImmersionPolicy.staminaCost()) return error(Retcode.ROGUE_STAMINA_NOT_ENOUGH);
            if (!request.useStamina() && progress.immersionKeys < 1) return error(Retcode.ITEM_NOT_ENOUGH);
            var run = instance.getRun(); var room = run.currentRoom();
            var plans = RogueImmersionPolicy.plan(run.areaId);
            var tab = player.getInventory().getTab(InventoryTabType.RELIC);
            if (tab.getSize() + plans.size() > tab.getMaxCapacity()) return error(Retcode.REQ_PARA_INVALID);
            var claim = new RogueProgress.ImmersionClaim(); claim.id = UUID.randomUUID().toString();
            if (run.immersionId == null) run.immersionId = UUID.randomUUID().toString();
            claim.runId = run.immersionId; claim.policyId = RogueImmersionPolicy.ID; claim.connectionId = connectionId; claim.packetId = packetId;
            claim.areaId = run.areaId; claim.siteId = room.siteId; claim.roomId = room.roomId; claim.groupId = prop.getGroupId();
            claim.instId = prop.getInstId(); claim.entityId = prop.getEntityId(); claim.useKey = !request.useStamina();
            claim.staminaCost = RogueImmersionPolicy.staminaCost(); claim.trailblazeExp = RogueImmersionPolicy.trailblazeExp(run.areaId);
            if (player.getLevel() >= GameConstants.MAX_TRAILBLAZER_LEVEL) { claim.credits = Math.multiplyExact(claim.trailblazeExp, 10); claim.trailblazeExp = 0; }
            claim.relics = plans;
            player.beginImmersionClaim(claim);
            finish(player, claim, true);
            return NativeRogueImmersion4752.result(0, claim);
        }
    }
    private static byte[] error(Retcode code) { return NativeRogueImmersion4752.result(code.getVal(), null); }
    public static byte[] exchange(Player player, int count, int packetId, String connectionId) {
        synchronized (player) {
            recover(player, true); var progress = player.getRogueProgress();
            if (progress.immersionExchanges != null) for (var previous : progress.immersionExchanges)
                if (previous.packetId == packetId && connectionId.equals(previous.connectionId))
                    return NativeRogueImmersion4752.exchangeResult(previous.count == count ? 0 : Retcode.REQ_PARA_INVALID.getVal(), previous.count);
            if (count < 1 || count > 12 || progress.immersionKeys > 12 - count)
                return NativeRogueImmersion4752.exchangeResult(Retcode.REQ_PARA_INVALID.getVal(), 0);
            int cost = Math.multiplyExact(count, RogueImmersionPolicy.staminaCost());
            if (player.getStamina() < cost) return NativeRogueImmersion4752.exchangeResult(Retcode.ROGUE_STAMINA_NOT_ENOUGH.getVal(), 0);
            var receipt = new RogueProgress.ImmersionExchange(); receipt.connectionId = connectionId; receipt.packetId = packetId; receipt.count = count;
            player.exchangeImmersionKeys(receipt, cost, 12);
            player.sendPacket(new PacketStaminaInfoScNotify(player)); syncKeys(player);
            return NativeRogueImmersion4752.exchangeResult(0, count);
        }
    }
    /** Called before login sends inventory and before accepting another claim. Never requires an active run. */
    public static void recover(Player player) {
        recover(player, false);
    }
    private static void recover(Player player, boolean publish) {
        synchronized (player) {
            var claims = player.getRogueProgress().immersionClaims; if (claims == null) return;
            for (var claim : claims) if (!claim.complete) finish(player, claim, publish);
        }
    }
    private static void finish(Player player, RogueProgress.ImmersionClaim claim, boolean publish) {
        if (!claim.paid || !RogueImmersionPolicy.ID.equals(claim.policyId)) throw new IllegalStateException("Invalid immersion recovery receipt");
        List<GameItem> items = new ArrayList<>();
        for (var plan : claim.relics) {
            var item = player.getInventory().persistImmersionRelic(plan); plan.responseUid = item.getInternalUid(); items.add(item);
        }
        player.finishImmersionClaim(claim);
        for (int i = 0; i < items.size(); i++) items.set(i, player.getInventory().installImmersionRelic(items.get(i)));
        if (publish) {
            player.sendPacket(new PacketPlayerSyncScNotify(items)); player.sendPacket(new PacketPlayerSyncScNotify(player));
            player.sendPacket(new PacketStaminaInfoScNotify(player)); syncKeys(player); refresh(player);
        }
    }
}
