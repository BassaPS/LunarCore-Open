package emu.lunarcore.game.challenge.tierce;

import java.util.ArrayList;
import java.util.Comparator;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.challenge.ChallengeGroupReward;
import emu.lunarcore.game.challenge.tierce.ChallengeTierceProgress.RewardClaim;
import emu.lunarcore.game.challenge.tierce.ChallengeTierceProgress.RewardItem;
import emu.lunarcore.game.inventory.tabs.InventoryTabType;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.ItemListOuterClass.ItemList;
import emu.lunarcore.proto.ItemOuterClass.Item;
import emu.lunarcore.server.game.Syncable;
import emu.lunarcore.server.packet.send.PacketPlayerSyncScNotify;

/** Earned prism rewards. Bit zero is the native Tierce receipt, never an ordinary star threshold. */
public final class ChallengeTierceRewards {
    private ChallengeTierceRewards() {}

    public static ItemList take(Player player, int groupId) {
        synchronized (player) {
            var progress = player.getChallengeTierceProgress();
            var claim = progress.rewardClaims.stream().filter(c -> c.groupId == groupId).findFirst().orElse(null);
            if (claim != null) return claim.complete ? null : finish(player, claim, true);
            var taken = player.getChallengeManager().getTakenRewards().get(groupId);
            if (taken != null && taken.hasTakenReward(0)) return null;
            var matches = ChallengeTierceGameData.rows().stream().filter(row -> {
                var pre = GameData.getChallengeExcelMap().get(row.preId);
                return pre != null && pre.getGroupID() == groupId;
            }).toList();
            // Ambiguous resource membership is not a reason to grant an arbitrary reward.
            if (matches.size() != 1) return null;
            var row = matches.getFirst();
            var history = progress.history(row.id);
            if (row.tierceTarget <= 0 || history == null || !history.passed
                    || !history.finishedTargets.contains(row.tierceTarget)) return null;
            var reward = GameData.getRewardExcelMap().get(row.rewardId);
            if (reward == null || reward.getRewards() == null || reward.getRewards().isEmpty())
                throw new IllegalStateException("Tierce reward resource unavailable: " + row.rewardId);
            claim = new RewardClaim(); claim.groupId = groupId; claim.challengeId = row.id; claim.rewardId = row.rewardId;
            for (var entry : reward.getRewards().int2IntEntrySet())
                claim.items.add(new RewardItem(entry.getIntKey(), entry.getIntValue()));
            claim.items.sort(Comparator.comparingInt(item -> item.id));
            validate(player, claim);
            // One save commits virtual balances with the durable plan. Material receipts
            // then commit with their pile counts. A retry/reconnect resumes, never re-adds.
            player.beginTierceRewardClaim(claim);
            return finish(player, claim, true);
        }
    }

    private static void validate(Player player, RewardClaim claim) {
        int newPiles = 0;
        for (var item : claim.items) {
            var excel = GameData.getItemExcelMap().get(item.id);
            if (item.count <= 0 || excel == null || excel.getItemMainType() == null)
                throw new IllegalStateException("Invalid Tierce reward item " + item.id);
            if (item.id == 1 || item.id == 2) {
                Math.addExact(item.id == 1 ? player.getHcoin() : player.getScoin(), item.count);
            } else {
                if (excel.getItemMainType().getTabType() != InventoryTabType.MATERIAL)
                    throw new IllegalStateException("Unsupported Tierce reward type " + item.id);
                var owned = player.getInventory().getMaterialByItemId(item.id);
                if (owned == null) newPiles++;
                if ((long)(owned == null ? 0 : owned.getCount()) + item.count > excel.getPileLimit())
                    throw new IllegalStateException("Tierce reward pile limit " + item.id);
            }
        }
        var tab = player.getInventory().getTab(InventoryTabType.MATERIAL);
        if (tab.getSize() + newPiles > tab.getMaxCapacity()) throw new IllegalStateException("Material inventory full");
    }

    private static ItemList finish(Player player, RewardClaim claim, boolean notify) {
        var changed = new ArrayList<Syncable>(); changed.add(player);
        var payload = ItemList.newInstance();
        for (var item : claim.items) {
            if (item.id != 1 && item.id != 2)
                changed.add(player.getInventory().grantTierceMaterial(claim.groupId, item.id, item.count));
            payload.addItemList(Item.newInstance().setItemId(item.id).setNum(item.count));
        }
        var taken = player.getChallengeManager().getTakenRewards().computeIfAbsent(claim.groupId,
                id -> new ChallengeGroupReward(player, id));
        if (!taken.hasTakenReward(0)) taken.setTakenReward(0);
        claim.complete = true;
        try { player.save(); }
        catch (RuntimeException failure) { claim.complete = false; throw failure; }
        if (notify) player.sendPacket(new PacketPlayerSyncScNotify(changed));
        return payload;
    }

    /** Before normal login data exposes balances, finish any interrupted earned claim. */
    public static void recover(Player player) {
        synchronized (player) {
            for (var claim : player.getChallengeTierceProgress().rewardClaims)
                if (!claim.complete) finish(player, claim, false);
        }
    }
}
