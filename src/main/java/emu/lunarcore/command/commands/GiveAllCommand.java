package emu.lunarcore.command.commands;

import java.util.ArrayList;
import java.util.List;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.ItemExcel;
import emu.lunarcore.game.avatar.GameAvatar;
import emu.lunarcore.game.enums.ItemMainType;
import emu.lunarcore.game.enums.ItemRarity;
import emu.lunarcore.game.enums.ItemSubType;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.player.Player;

@Command(
        label = "giveall", 
        aliases = {"ga"}, 
        permission = "player.give", 
        requireTarget = true, 
        desc = "/giveall {materials | avatars | lightcones | relics | unlocks | skins | food} [lv<数>] - 一括付与・全解放を行います"
)
public class GiveAllCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        String type = args.get(0).toLowerCase();

        switch (type) {
            default -> args.sendMessage("種類を指定してください: /giveall <materials | avatars | lightcones | relics | unlocks | skins | food>");
            case "m", "materials", "mats" -> {
                List<GameItem> items = new ArrayList<>();

                // Character/Relic/Lightcone upgrade materials
                for (ItemExcel excel : GameData.getItemExcelMap().values()) {
                    int purpose = excel.getPurposeType();
                    if ((purpose >= 1 && purpose <= 7) || purpose == 10) {
                        items.add(new GameItem(excel, 10_000));
                    }
                }
                // Relic synthesis & reroll materials
                for (int id : new int[] {235, 236, 237, 238}) {
                    var ex = GameData.getItemExcelMap().get(id);
                    if (ex != null) items.add(new GameItem(ex, id == 235 ? 10_000 : 100));
                }

                // Credits
                items.add(new GameItem(2, 100_000_000));

                // Add to target's inventory
                target.getInventory().addItems(items, true);

                // Send message
                args.sendMessage("育成・合成素材 " + items.size() + " 種類と信用ポイントを付与しました。");
            }
            case "lc", "lightcones" -> {
                // Make sure we dont go over the inventory limit
                var tab = args.getTarget().getInventory().getTabByItemType(ItemMainType.Equipment);
                if (tab.getSize() >= tab.getMaxCapacity()) {
                    args.sendMessage("光円錐の所持上限に達しています。");
                    return;
                }
                
                // Get lightcones
                List<GameItem> items = GameData.getItemExcelMap().values()
                        .stream()
                        .filter(ItemExcel::isEquipment)
                        .map(excel -> {
                            var item = new GameItem(excel, 1);
                            args.setProperties(item);
                            return item;
                        })
                        .toList();

                // Add to target's inventory
                target.getInventory().addItems(items, true);

                // Send message
                args.sendMessage("光円錐 " + items.size() + " 個を付与しました。");
            }
            case "r", "relics" -> {
                // Make sure we dont go over the inventory limit
                var tab = args.getTarget().getInventory().getTabByItemType(ItemMainType.Relic);
                if (tab.getSize() >= tab.getMaxCapacity()) {
                    args.sendMessage("遺物の所持上限に達しています。");
                    return;
                }
                
                // Get relics
                List<GameItem> items = GameData.getItemExcelMap().values()
                        .stream()
                        .filter(excel -> excel.isRelic() && excel.getRarity() == ItemRarity.SuperRare)
                        .map(excel -> {
                            var item = new GameItem(excel, 1);
                            args.setProperties(item);
                            return item;
                        })
                        .toList();
                
                // Add to target's inventory
                target.getInventory().addItems(items, true);

                // Send message
                args.sendMessage("★5遺物 " + items.size() + " 個を付与しました。");
            }
            case "a", "characters", "avatars" -> {
                // Eidolon items
                List<GameItem> items = new ArrayList<>();
                
                // All playable avatars and their eidolons (exclude 60xx/7xxx/89xx NPC/story clones)
                for (var excel : GameData.getAvatarExcelMap().values()) {
                    if (!excel.isPlayableAvatar()) continue;
                    // Get avatar id
                    GameAvatar avatar = target.getAvatarById(excel.getAvatarID());
                    
                    // Add avatar
                    if (avatar == null) {
                        // Add avatar
                        avatar = new GameAvatar(excel);
                        args.setProperties(avatar); // Set avatar properties

                        target.getAvatars().addAvatar(avatar);
                    }
                    
                    // Get eidolon excel
                    ItemExcel itemExcel = GameData.getItemExcelMap().get(excel.getRankUpItemId());
                    if (itemExcel == null || itemExcel.getItemSubType() != ItemSubType.Eidolon) {
                        continue;
                    }
                    
                    // Calculate how many eidolons we need
                    int rankCount = avatar.getRank();
                    GameItem rankItem = target.getInventory().getMaterialByItemId(itemExcel.getId());
                    if (rankItem != null) {
                        rankCount += rankItem.getCount();
                    }
                    
                    // Add eidolons
                    int amount = 6 - rankCount;
                    if (amount > 0) {
                        items.add(new GameItem(itemExcel, amount));
                    }
                }
                
                // Add to target's inventory
                if (items.size() > 0) {
                    target.getInventory().addItems(items, true);
                }

                // Send message
                args.sendMessage("全キャラクターと星魂を付与しました。");
            }
            case "skins" -> {
                for (var excel : GameData.getAvatarSkinExcelMap().values()) {
                    target.getUnlocks().addAvatarSkin(excel.getId());
                }
                
                // Send message
                args.sendMessage("全キャラスキンを解放しました。");
            }
            case "unlocks", "usables", "icons", "cosmetics", "phone" -> {
                var paData = emu.lunarcore.game.prioritya.PriorityAGameData.get();
                for (var excel : GameData.getPlayerIconExcelMap().values()) {
                    target.getUnlocks().addHeadIcon(excel.getId());
                }
                for (int frameId : paData.validHeadFrameIds()) {
                    target.getUnlocks().addHeadIconFrame(frameId);
                }
                if (target.getHeadIconFrame() <= 0 && !paData.validHeadFrameIds().isEmpty()) {
                    int defaultFrame = paData.validHeadFrameIds().contains(226004) ? 226004 : paData.validHeadFrameIds().iterator().next();
                    target.setHeadIconFrame(defaultFrame);
                }
                for (var excel : GameData.getChatBubbleExcelMap().values()) {
                    target.getUnlocks().addChatBubble(excel.getId());
                }
                for (var excel : GameData.getPhoneThemeExcelMap().values()) {
                    target.getUnlocks().addPhoneTheme(excel.getId());
                }
                for (int caseId : paData.validPhoneCaseIds()) {
                    target.getUnlocks().addPhoneCase(caseId);
                }
                for (int outfitItemId : paData.validPlayerOutfitItemIds()) {
                    target.getUnlocks().addPlayerOutfit(outfitItemId);
                }
                for (var excel : GameData.getAvatarSkinExcelMap().values()) {
                    target.getUnlocks().addAvatarSkin(excel.getId());
                }
                target.getPriorityAManager().unlockAllPersonalCards();
                target.sendPacket(new emu.lunarcore.server.packet.send.PacketPlayerSyncScNotify(target.getUnlocks()));
                target.sendPacket(new emu.lunarcore.server.packet.send.PacketGetPlayerBoardDataScRsp(target));
                target.sendPacket(new emu.lunarcore.server.packet.send.PacketGetPhoneDataScRsp(target));
                target.sendPacket(new emu.lunarcore.server.packet.send.PacketGetAvatarDataScRsp(target));
                
                args.sendMessage("全アイコン・アイコンフレーム・チャット吹き出し・スマホ壁紙・ケース・開拓コーデ・プロフィールカード・キャラスキンを解放しました！");
            }
            case "consumables", "food" -> {
                // Get consumables
                List<GameItem> items = GameData.getItemExcelMap().values()
                        .stream()
                        .filter(excel -> excel.getItemSubType() == ItemSubType.Food)
                        .map(excel -> new GameItem(excel, 1000))
                        .toList();
                
                // Add to target's inventory
                target.getInventory().addItems(items, true);

                // Send message
                args.sendMessage("消耗品（料理など） " + items.size() + " 種類を付与しました。");
            }
        }
    }

}
