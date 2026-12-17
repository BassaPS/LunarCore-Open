package emu.lunarcore.game.inventory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;

import emu.lunarcore.GameConstants;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.GameDepot;
import emu.lunarcore.data.common.ItemParam;
import emu.lunarcore.data.common.ItemParam.ItemParamType;
import emu.lunarcore.data.excel.*;
import emu.lunarcore.data.excel.ItemComposeExcel.FormulaType;
import emu.lunarcore.game.avatar.GameAvatar;
import emu.lunarcore.game.enums.ItemRarity;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.BaseGameService;
import emu.lunarcore.server.game.GameServer;
import emu.lunarcore.server.packet.send.*;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import us.hebi.quickbuf.RepeatedInt;

public class InventoryService extends BaseGameService {

    public InventoryService(GameServer server) {
        super(server);
    }

    // === Avatars ===

    public List<GameItem> levelUpAvatar(Player player, int avatarId, Collection<ItemParam> items) {
        // Get avatar
        GameAvatar avatar = player.getAvatarById(avatarId);
        if (avatar == null) return null;

        AvatarPromotionExcel promoteData = GameData.getAvatarPromotionExcelMap().get(avatarId, avatar.getPromotion());
        if (promoteData == null) return null;

        // Exp gain
        int amount = 0;

        // Verify items
        for (ItemParam param : items) {
            GameItem item = player.getInventory().getItemByParam(param);
            if (item == null || item.getExcel().getAvatarExp() == 0 || item.getCount() < param.getCount()) {
                return null;
            }

            amount += item.getExcel().getAvatarExp() * param.getCount();
        }

        // Verify credits
        int cost = amount / 10;
        if (player.getScoin() < cost) {
            return null;
        }

        // Pay items
        player.getInventory().removeItemsByParams(items);
        player.addSCoin(-cost);

        // Level up
        int maxLevel = promoteData.getMaxLevel();
        int level = avatar.getLevel();
        int exp = avatar.getExp();
        int reqExp = GameData.getAvatarExpRequired(avatar.getExcel().getExpGroup(), level);

        while (amount > 0 && reqExp > 0 && level < maxLevel) {
            // Do calculations
            int toGain = Math.min(amount, reqExp - exp);
            exp += toGain;
            amount -= toGain;
            // Level up
            if (exp >= reqExp) {
                // Exp
                exp = 0;
                level += 1;
                // Set req exp
                reqExp = GameData.getAvatarExpRequired(avatar.getExcel().getExpGroup(), level);
            }
        }

        // Done
        avatar.setLevel(level);
        avatar.setExp(exp);

        avatar.save();
        player.save();

        // Calculate leftover exp
        var leftoverItems = new ItemParamMap();
        
        while (GameDepot.getAvatarExpExcels().size() > 0) {
            int oldAmount = amount;
            for (var expExcel : GameDepot.getAvatarExpExcels()) {
                if (amount >= expExcel.getExp()) {
                    leftoverItems.put(expExcel.getItemID(), leftoverItems.get(expExcel.getItemID()) + 1);
                    amount -= expExcel.getExp();
                    break;
                }
            }
            if (oldAmount == amount) break;
        }
        
        // Create leftover exp items
        List<GameItem> returnItems = player.getInventory().addItems(leftoverItems);

        // Send packets
        player.sendPacket(new PacketPlayerSyncScNotify(avatar));
        return returnItems;
    }

    public boolean promoteAvatar(Player player, int avatarId) {
        // Get avatar
        GameAvatar avatar = player.getAvatarById(avatarId);
        if (avatar == null || avatar.getPromotion() >= avatar.getExcel().getMaxPromotion()) return false;

        AvatarPromotionExcel promotion = GameData.getAvatarPromotionExcelMap().get(avatarId, avatar.getPromotion());
        // Sanity check
        if ((promotion == null) || avatar.getLevel() < promotion.getMaxLevel() || player.getLevel() < promotion.getPlayerLevelRequire() || player.getWorldLevel() < promotion.getWorldLevelRequire()) {
            return false;
        }

        // Verify item params
        if (!player.getInventory().hasItems(promotion.getPromotionCostList())) {
            return false;
        }

        // Pay items
        player.getInventory().removeItemsByParams(promotion.getPromotionCostList());

        // Promote
        avatar.setPromotion(avatar.getPromotion() + 1);

        avatar.save();
        player.save();

        // Send packets
        player.sendPacket(new PacketPlayerSyncScNotify(avatar));
        return true;
    }

    public boolean unlockSkillTreeAvatar(Player player, int avatarId, int anchorId, int targetLevel) {
        // Get avatar + Skill Tree data
        GameAvatar avatar = player.getAvatarById(avatarId);
        if (avatar == null) return false;

        // Get current level
        int curLevel = avatar.getSkillTree().get(anchorId);
        int level = curLevel + 1;
        
        // Sanity check
        if (level > targetLevel) {
            return false;
        }
        
        // Setup item params
        var cost = new ItemParamMap();
        
        for (; level <= targetLevel; level++) {
            AvatarSkillTreeExcel skillTree = GameData.getAvatarSkilltree(avatarId, avatar.getEnhanceId(), anchorId, level);
            if (skillTree == null) return false;
            
            // Add to item cost
            cost.add(skillTree.getMaterialList());
        }
        
        // Get cost list
        var materialList = cost.toItemParamList();

        // Verify item params
        if (!player.getInventory().hasItems(materialList)) {
            return false;
        }

        // Pay items
        player.getInventory().removeItemsByParams(materialList);

        // Set skill level
        avatar.getSkillTree().put(anchorId, targetLevel);

        // Save player
        player.save();

        // Save avatar and send packets
        if (avatar.getMultiPath() != null) {
            avatar.getMultiPath().save();
        } else {
            avatar.save();
        }
        
        player.sendPacket(new PacketPlayerSyncScNotify(avatar));
        
        return true;
    }

    public boolean rankUpAvatar(Player player, int avatarId) {
        // Get avatar
        GameAvatar avatar = player.getAvatarById(avatarId);
        if (avatar == null || avatar.getRank() >= avatar.getExcel().getMaxRank()) return false;
        
        int rankId = avatar.getExcel().getRankId(avatar.getRank());
        AvatarRankExcel rankData = GameData.getAvatarRankExcelMap().get(rankId);
        if (rankData == null) return false;
        
        // Verify items
        if (!player.getInventory().hasItems(rankData.getUnlockCost())) {
            return false;
        }
        
        // Pay items
        player.getInventory().removeItemsByParams(rankData.getUnlockCost());

        // Add rank
        avatar.setRank(avatar.getRank() + 1);
        
        // Save avatar and send packets
        if (avatar.getMultiPath() != null) {
            avatar.getMultiPath().save();
        } else {
            avatar.save();
        }
        
        player.sendPacket(new PacketPlayerSyncScNotify(avatar));
        
        return true;
    }
    
    public List<GameItem> takePromotionRewardAvatar(Player player, int avatarId, int promotion) {
        // Get avatar
        GameAvatar avatar = player.getAvatarById(avatarId);
        if (avatar == null) {
            return null;
        }
        
        // Sanity
        if (promotion <= 0 || promotion > avatar.getPromotion()) {
            return null;
        }
        
        // Make sure promotion level is odd + Make sure promotion reward isnt already taken
        if (promotion % 2 == 0 || avatar.hasTakenReward(promotion)) {
            return null;
        }
        
        // Set reward as taken
        avatar.takeReward(promotion);
        avatar.save();
        
        // Setup rewards
        List<GameItem> rewards = new ArrayList<>();
        rewards.add(new GameItem(101, 1)); // Promotion reward is in excels, but we will hardcode it for now as its easier

        // Add items to player inventory
        player.getInventory().addItems(rewards);
        
        // Send packets
        player.sendPacket(new PacketPlayerSyncScNotify(avatar));
        return rewards;
    }
    
    public GameAvatar markAvatar(Player player, int avatarId, boolean isMarked) {
        // Get avatar
        GameAvatar avatar = player.getAvatarById(avatarId);
        if (avatar == null) return null;
        
        // Mark avatar
        avatar.setMarked(isMarked);
        avatar.save();
        
        // Send packets
        player.sendPacket(new PacketPlayerSyncScNotify(avatar));
        return avatar;
    }

    // === Equipment ===

    public List<GameItem> levelUpEquipment(Player player, int equipId, Collection<ItemParam> items) {
        if (player == null) return null;
        synchronized (player) {
            synchronized (player.getInventory()) {
                try {
                    return levelUpEquipmentLocked(player, equipId, items);
                } catch (ArithmeticException invalidCost) {
                    return null;
                }
            }
        }
    }

    private List<GameItem> levelUpEquipmentLocked(Player player, int equipId, Collection<ItemParam> items) {
        // Get equipment
        GameItem equip = player.getInventory().getItemByUid(equipId);

        if (equip == null || equip.getExcel() == null || !equip.getExcel().isEquipment()) {
            return null;
        }

        EquipmentPromotionExcel promoteData = GameData.getEquipmentPromotionExcelMap().get(equip.getItemId(), equip.getPromotion());
        if (promoteData == null) return null;
        if (equip.getLevel() < 1 || equip.getLevel() >= promoteData.getMaxLevel() || equip.getExp() < 0) return null;
        items = normalizeEnhancementCosts(player.getInventory(), equip, items);
        if (items == null) return null;

        // Exp gain
        int cost = 0;
        int amount = 0;

        // Verify items
        for (ItemParam param : items) {
            GameItem item = player.getInventory().getItemByParam(param);
            if (item.getExcel().getEquipmentExp() <= 0 || item.getExcel().getEquipmentExpCost() < 0) {
                return null;
            }

            var experience = EquipmentExperienceData.providedExperience(item);
            if (experience.isEmpty()) return null;
            amount = Math.addExact(amount, Math.multiplyExact(experience.getAsInt(), param.getCount()));
            cost = Math.addExact(cost, Math.multiplyExact(item.getExcel().getEquipmentExpCost(), param.getCount()));
        }

        // Verify credits
        if (player.getScoin() < cost) {
            return null;
        }

        // Level up
        int maxLevel = promoteData.getMaxLevel();
        int level = equip.getLevel();
        int exp = equip.getExp();
        int reqExp = GameData.getEquipmentExpRequired(equip.getExcel().getEquipmentExcel().getExpType(), level);
        if (reqExp <= 0 || exp >= reqExp) return null;

        while (amount > 0 && reqExp > 0 && level < maxLevel) {
            // Do calculations
            int toGain = Math.min(amount, reqExp - exp);
            exp += toGain;
            amount -= toGain;
            // Level up
            if (exp >= reqExp) {
                // Exp
                exp = 0;
                level += 1;
                // Set req exp
                reqExp = GameData.getEquipmentExpRequired(equip.getExcel().getEquipmentExcel().getExpType(), level);
            }
        }
        if (amount > 0 && level < maxLevel && reqExp <= 0) return null;

        // Pay items only after validation and the level calculation have succeeded.
        player.getInventory().removeItemsByParams(items);
        player.addSCoin(-cost);

        // Done
        equip.setLevel(level);
        equip.setExp(exp);

        equip.save();
        player.save();

        // Calculate leftover exp
        var leftoverItems = new ItemParamMap();
        
        while (GameDepot.getEquipmentExpExcels().size() > 0) {
            int oldAmount = amount;
            for (var expExcel : GameDepot.getEquipmentExpExcels()) {
                if (expExcel.getExpProvide() > 0 && amount >= expExcel.getExpProvide()) {
                    int count = amount / expExcel.getExpProvide();
                    leftoverItems.put(expExcel.getItemID(), leftoverItems.get(expExcel.getItemID()) + count);
                    amount -= expExcel.getExpProvide() * count;
                    break;
                }
            }
            if (oldAmount == amount) break;
        }
        
        // Create leftover exp items
        List<GameItem> returnItems = player.getInventory().addItems(leftoverItems);

        // Send packets
        player.sendPacket(new PacketPlayerSyncScNotify(equip));
        return returnItems;
    }

    public boolean promoteEquipment(Player player, int equipId) {
        // Get equipment
        GameItem equip = player.getInventory().getItemByUid(equipId);

        if (equip == null || !equip.getExcel().isEquipment() || equip.getPromotion() >= equip.getExcel().getEquipmentExcel().getMaxPromotion()) {
            return false;
        }

        EquipmentPromotionExcel promotion = GameData.getEquipmentPromotionExcelMap().get(equip.getItemId(), equip.getPromotion());
        // Sanity check
        if ((promotion == null) || equip.getLevel() < promotion.getMaxLevel() || player.getLevel() < promotion.getPlayerLevelRequire() || player.getWorldLevel() < promotion.getWorldLevelRequire()) {
            return false;
        }

        // Verify items
        for (ItemParam param : promotion.getPromotionCostList()) {
            GameItem item = player.getInventory().getItemByParam(param);
            if (item == null || item.getCount() < param.getCount()) {
                return false;
            }
        }

        // Verify credits
        if (player.getScoin() < promotion.getPromotionCostCoin()) {
            return false;
        }

        // Pay items
        player.getInventory().removeItemsByParams(promotion.getPromotionCostList());
        player.addSCoin(-promotion.getPromotionCostCoin());

        // Promote
        equip.setPromotion(equip.getPromotion() + 1);

        equip.save();
        player.save();

        // Send packets
        player.sendPacket(new PacketPlayerSyncScNotify(equip));
        return true;
    }

    public boolean rankUpEquipment(Player player, int equipId, List<ItemParam> items) {
        if (player == null) return false;
        synchronized (player) {
            synchronized (player.getInventory()) {
                try {
                    return rankUpEquipmentLocked(player, equipId, items);
                } catch (ArithmeticException invalidCost) {
                    return false;
                }
            }
        }
    }

    private boolean rankUpEquipmentLocked(Player player, int equipId, Collection<ItemParam> items) {
        // Get avatar
        GameItem equip = player.getInventory().getItemByUid(equipId);

        if (equip == null || equip.getExcel() == null || !equip.getExcel().isEquipment()
                || equip.getRank() < 1 || equip.getRank() >= equip.getExcel().getEquipmentExcel().getMaxRank()) {
            return false;
        }
        items = normalizeEnhancementCosts(player.getInventory(), equip, items);
        if (items == null) return false;
        
        // Rank up amount
        int amount = 0;

        // Verify items
        for (ItemParam param : items) {
            GameItem item = player.getInventory().getItemByParam(param);
            if (!equip.getExcel().getEquipmentExcel().isRankUpItem(item)) {
                return false;
            }

            // The native selection UI adds rank for equipment and count for configured pile materials.
            int gain = item.getExcel().isEquipment() ? item.getRank() : param.getCount();
            if (gain <= 0 || (param.getType() == ItemParamType.UNIQUE && !item.getExcel().isEquipment())) return false;
            amount = Math.addExact(amount, gain);
        }

        int rank = Math.min(Math.addExact(equip.getRank(), amount), equip.getExcel().getEquipmentExcel().getMaxRank());

        // Pay items
        player.getInventory().removeItemsByParams(items);

        // Add rank
        equip.setRank(rank);
        equip.save();

        // Send packets
        player.sendPacket(new PacketPlayerSyncScNotify(equip));
        return true;
    }

    // === Relic ===

    public List<GameItem> levelUpRelic(Player player, int equipId, Collection<ItemParam> items) {
        if (player == null) return null;
        synchronized (player) {
            synchronized (player.getInventory()) {
                try {
                    return levelUpRelicLocked(player, equipId, items);
                } catch (ArithmeticException invalidCost) {
                    return null;
                }
            }
        }
    }

    private List<GameItem> levelUpRelicLocked(Player player, int equipId, Collection<ItemParam> items) {
        // Get relic
        GameItem equip = player.getInventory().getItemByUid(equipId);

        if (equip == null || equip.getExcel() == null || !equip.getExcel().isRelic()) {
            return null;
        }
        if (equip.getLevel() < 0 || equip.getLevel() >= equip.getExcel().getRelicExcel().getMaxLevel()
                || equip.getExp() < 0 || equip.getTotalExp() < 0) return null;
        items = normalizeEnhancementCosts(player.getInventory(), equip, items);
        if (items == null) return null;

        // Exp gain
        int cost = 0;
        int amount = 0;

        // Verify items
        for (ItemParam param : items) {
            GameItem item = player.getInventory().getItemByParam(param);
            if (item.getExcel().getRelicExp() <= 0 || item.getExcel().getRelicExpCost() < 0 || item.getTotalExp() < 0) {
                return null;
            }

            amount = Math.addExact(amount, Math.multiplyExact(item.getExcel().getRelicExp(), param.getCount()));
            cost = Math.addExact(cost, Math.multiplyExact(item.getExcel().getRelicExpCost(), param.getCount()));

            if (item.getTotalExp() > 0) {
                amount = Math.addExact(amount, (int) Math.floor(item.getTotalExp() * 0.80D));
            }
        }

        // Verify credits
        if (player.getScoin() < cost) {
            return null;
        }

        // Level up
        int maxLevel = equip.getExcel().getRelicExcel().getMaxLevel();
        int level = equip.getLevel();
        int exp = equip.getExp();
        int totalExp = equip.getTotalExp();
        int upgrades = 0;
        int reqExp = GameData.getRelicExpRequired(equip.getExcel().getRelicExcel().getExpType(), level);
        if (reqExp <= 0 || exp >= reqExp) return null;

        while (amount > 0 && reqExp > 0 && level < maxLevel) {
            // Do calculations
            int toGain = Math.min(amount, reqExp - exp);
            exp += toGain;
            totalExp = Math.addExact(totalExp, toGain);
            amount -= toGain;
            // Level up
            if (exp >= reqExp) {
                // Exp
                exp = 0;
                level += 1;
                // Check upgrades
                if (level % 3 == 0) {
                    upgrades++;
                }
                // Set req exp
                reqExp = GameData.getRelicExpRequired(equip.getExcel().getRelicExcel().getExpType(), level);
            }
        }
        if (amount > 0 && level < maxLevel && reqExp <= 0) return null;

        // Pay items only after validation and the level calculation have succeeded.
        player.getInventory().removeItemsByParams(items);
        player.addSCoin(-cost);

        // Add affixes
        if (upgrades > 0) {
            equip.addRandomSubAffixes(upgrades);
        }

        // Done
        equip.setLevel(level);
        equip.setExp(exp);
        equip.setTotalExp(totalExp);

        equip.save();
        player.save();

        // Calculate leftover exp
        var leftoverItems = new ItemParamMap();

        while (GameDepot.getRelicExpExcels().size() > 0) {
            int oldAmount = amount;
            for (var expExcel : GameDepot.getRelicExpExcels()) {
                if (expExcel.getExpProvide() > 0 && amount >= expExcel.getExpProvide()) {
                    int count = amount / expExcel.getExpProvide();
                    leftoverItems.put(expExcel.getItemID(), leftoverItems.get(expExcel.getItemID()) + count);
                    amount -= expExcel.getExpProvide() * count;
                    break;
                }
            }
            if (oldAmount == amount) break;
        }
        
        // Create leftover exp items
        List<GameItem> returnItems = player.getInventory().addItems(leftoverItems);

        // Send packets
        player.sendPacket(new PacketPlayerSyncScNotify(equip));
        return returnItems;
    }

    /** Validate the complete cost set under player -> inventory locks before any mutation. */
    private List<ItemParam> normalizeEnhancementCosts(Inventory inventory, GameItem target, Collection<ItemParam> items) {
        if (items == null || items.isEmpty()) return null;
        var unique = new IntOpenHashSet();
        var piles = new LinkedHashMap<Integer, Integer>();
        var normalized = new ArrayList<ItemParam>(items.size());
        for (ItemParam param : items) {
            if (param == null || param.getId() <= 0 || param.getCount() <= 0) return null;
            if (param.getType() == ItemParamType.UNIQUE) {
                if (param.getCount() != 1 || !unique.add(param.getId())) return null;
                normalized.add(new ItemParam(ItemParamType.UNIQUE, param.getId(), 1));
            } else if (param.getType() == ItemParamType.PILE) {
                piles.put(param.getId(), Math.addExact(piles.getOrDefault(param.getId(), 0), param.getCount()));
            } else {
                return null;
            }
        }
        for (var pile : piles.entrySet()) normalized.add(new ItemParam(pile.getKey(), pile.getValue()));
        for (ItemParam param : normalized) {
            GameItem item = inventory.getItemByParam(param);
            if (item == null || item == target || item.getExcel() == null || item.getCount() < param.getCount()
                    || item.isLocked() || item.isEquipped() || item.getEquipAvatar() != null || item.getEquipAvatarExcelId() != 0) return null;
            if ((param.getType() == ItemParamType.PILE) == item.getExcel().isEquippable()) return null;
        }
        return normalized;
    }
    
    public void reforgeRelic(Player player, int relicUniqueId) {
        // Get relic
        GameItem equip = player.getInventory().getItemByUid(relicUniqueId);

        if (equip == null || !equip.getExcel().isRelic()) {
            return;
        }
        
        // Sanity checks
        if (equip.getLevel() != 15) {
            return;
        }
        
        // Verify material cost
        if (player.getInventory().hasItems(GameConstants.RELIC_REFORGE_COST)) {
            player.getInventory().removeItemsByParams(GameConstants.RELIC_REFORGE_COST);
        } else {
            return;
        }
        
        // Reroll
        equip.reforgeSubAffixes();
        
        // Send packet
        player.sendPacket(new PacketPlayerSyncScNotify(equip));
    }
    
    public void confirmReforgeRelic(Player player, int relicUniqueId, boolean keep) {
        // Get relic
        GameItem equip = player.getInventory().getItemByUid(relicUniqueId);

        if (equip == null || !equip.getExcel().isRelic()) {
            return;
        }
        
        // Sanity checks
        if (equip.getReforgedSubAffixes() == null) {
            return;
        }
        
        // Reroll
        equip.confirmReforge(keep);
        equip.save();
        
        // Send packet
        player.sendPacket(new PacketPlayerSyncScNotify(equip));
    }

    // === Etc ===

    public void lockItems(Player player, RepeatedInt list, boolean locked) {
        // List of items to update on the client
        List<GameItem> items = new ArrayList<>();
        
        // Lock items
        for (int equipId : list) {
            GameItem item = player.getInventory().getItemByUid(equipId);
            if (item == null || !item.getExcel().isEquippable() || item.isDiscarded()) {
                continue;
            }
            
            item.setLocked(locked);
            item.save();
            
            items.add(item);
        }
        
        // Send packet
        if (items.size() > 0) {
            player.sendPacket(new PacketPlayerSyncScNotify(items));
        }
    }
    
    public void discardRelics(Player player, RepeatedInt list, boolean discarded) {
        // List of items to update on the client
        List<GameItem> items = new ArrayList<>();
        
        // Discard items
        for (int equipId : list) {
            GameItem item = player.getInventory().getItemByUid(equipId);
            if (item == null || !item.getExcel().isEquippable() || item.isLocked()) {
                continue;
            }
            
            item.setDiscarded(discarded);
            item.save();
            
            items.add(item);
        }
        
        // Send packet
        if (items.size() > 0) {
            player.sendPacket(new PacketPlayerSyncScNotify(items));
        }
    }

    public List<GameItem> sellItems(Player player, boolean toMaterials, List<ItemParam> items) {
        // Verify items
        var returnItems = new ItemParamMap();

        for (ItemParam param : items) {
            // Get item in inventory
            GameItem item = player.getInventory().getItemByParam(param);
            if (item == null || item.isLocked() || item.getCount() < param.getCount()) {
                return null;
            }

            // Add return items
            if (item.getExcel().getRarity() == ItemRarity.SuperRare && !toMaterials) {
                // Relic remains
                returnItems.add(GameConstants.RELIC_REMAINS_ID, 10);
            } else {
                // Add basic return items
                for (ItemParam ret : item.getExcel().getReturnItemIDList()) {
                    returnItems.add(ret.getId(), ret.getCount());
                }
            }
        }

        // Delete items
        player.getInventory().removeItemsByParams(items);

        // Add return items
        return player.getInventory().addItems(returnItems);
    }
    
    public boolean destroyItem(Player player, int itemId, int count) {
        // Sanity check
        if (count <= 0) return true;
        
        // Remove items from inventory
        if (player.getInventory().removePileItem(itemId, count)) {
            return true;
        } else {
            return false;
        }
    }
    
    public List<GameItem> composeItem(Player player, int composeId, int count, List<ItemParam> costItems) {
        // Sanity check
        if (count <= 0) return null;
        
        // Get item compose excel data
        ItemComposeExcel excel = GameData.getItemComposeExcelMap().get(composeId);
        if (excel == null) return null;
        
        // Composed item list
        List<GameItem> items = new ArrayList<>();
        
        if (excel.getFormulaType() == FormulaType.Normal) { // Material synthesis
            // Verify items + credits
            if (!player.getInventory().hasItems(excel.getMaterialCost(), count) || !player.getInventory().hasScoin(excel.getCoinCost() * count)) {
                return null;
            }
            
            // Pay items
            player.getInventory().removeItemsByParams(excel.getMaterialCost(), count);
            player.addSCoin(-excel.getCoinCost() * count);
            
            // Create item
            items.add(new GameItem(excel.getItemID(), count));
        } else if (excel.getFormulaType() == FormulaType.Sepcial) { // Material exchange
            // Verify items
            int totalAmount = 0;
            
            for (ItemParam param : costItems) {
                // Make sure param item is in special material cost
                if (!excel.getSpecialMaterialCost().contains(param.getId())) {
                    return null;
                }

                // Make sure we have enough
                GameItem costItem = player.getInventory().getItemByParam(param);
                if (costItem == null) return null;

                // Verify amount
                if (costItem.getCount() >= param.getCount()) {
                    totalAmount += param.getCount();
                }
            }

            // Sanity check the amount of materials were exchanging
            if (totalAmount != count * excel.getSpecialMaterialCostNumber()) {
                return null;
            }
            
            // Pay items
            player.getInventory().removeItemsByParams(costItems);
            
            // Create item
            items.add(new GameItem(excel.getItemID(), count));
        }
        
        // Add items to inventory
        if (items.size() > 0) {
            player.getInventory().addItems(items);
            return items;
        } else {
            return null;
        }
    }
    
    public List<GameItem> composeRelic(Player player, int composeId, int relicId, int count, int mainAffix, RepeatedInt subAffixList) {
        int[] subs = new int[subAffixList != null ? subAffixList.length() : 0];
        for (int i = 0; i < subs.length; i++) subs[i] = subAffixList.get(i);
        return composeRelic(player, composeId, relicId, count, mainAffix, subs);
    }

    public List<GameItem> composeRelic(Player player, int composeId, int relicId, int count, int mainAffix, int[] subAffixIds) {
        // Sanity check
        if (count <= 0) return null;
        
        // Get item compose excel data
        ItemComposeExcel excel = GameData.getItemComposeExcelMap().get(composeId);
        if (excel == null || excel.getFormulaType() != FormulaType.SelectedRelic) {
            return null;
        }
        
        // Verify relic ids
        if (excel.getRelicList() == null || !excel.getRelicList().contains(relicId)) {
            return null;
        }
        
        // Get relic excel
        ItemExcel itemExcel = GameData.getItemExcelMap().get(relicId);
        if (itemExcel == null) return null;
        
        // Build cost items
        List<ItemParam> costItems = new ArrayList<>();
        costItems.addAll(excel.getMaterialCost());
        
        // Check main affix
        if (mainAffix > 0) {
            // Add special material cost
            for (int specialId : excel.getSpecialMaterialCost()) {
                costItems.add(new ItemParam(specialId, 1));
            }
        }
        
        // Check sub affixes (filter strictly positive IDs to avoid QuickBuf trailing-zero bug)
        var subAffixes = new IntOpenHashSet();
        if (subAffixIds != null) {
            for (int sid : subAffixIds) {
                if (sid > 0) subAffixes.add(sid);
            }
        }
        if (subAffixes.size() == 1) {
            costItems.add(new ItemParam(GameConstants.RELIC_COMPOSE_SUB_AFFIX_ITEM, 1));
        } else if (subAffixes.size() == 2) {
            costItems.add(new ItemParam(GameConstants.RELIC_COMPOSE_SUB_AFFIX_ITEM, 4));
        } else if (subAffixes.size() > 2) {
            // Invalid request
            return null;
        }
        
        // TODO verify sub affixes on item
        
        // Verify items + credits
        if (!player.getInventory().hasItems(costItems, count) || !player.getInventory().hasScoin(excel.getCoinCost() * count)) {
            return null;
        }
        
        // Pay items
        player.getInventory().removeItemsByParams(costItems, count);
        player.addSCoin(-excel.getCoinCost() * count);
        
        // Compose item(s)
        List<GameItem> items = new ArrayList<>();
        
        for (int i = 0; i < count; i++) {
            GameItem item = new GameItem(itemExcel, 1, mainAffix, subAffixes);
            items.add(item);
        }
        
        // Add items to inventory
        player.getInventory().addItems(items);
        
        return items;
    }
}
