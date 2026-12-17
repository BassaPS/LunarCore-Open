package emu.lunarcore.command.commands;

import java.util.ArrayList;
import java.util.List;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.command.JpTextMapCatalog;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.prioritya.PriorityAGameData;
import emu.lunarcore.server.packet.send.PacketGetAvatarDataScRsp;
import emu.lunarcore.server.packet.send.PacketGetPhoneDataScRsp;
import emu.lunarcore.server.packet.send.PacketGetPlayerBoardDataScRsp;
import emu.lunarcore.server.packet.send.PacketPlayerSyncScNotify;
import emu.lunarcore.util.Utils;

@Command(
        label = "cosmetic",
        aliases = {"phone", "wallpaper", "theme", "card", "frame", "outfit"},
        permission = "player.give",
        requireTarget = true,
        desc = "/cosmetic [card <ID> | frame <226001-226004|off>] - スマホ壁紙・アイコン・アイコンフレーム・チャット吹き出し・開拓コーデ・カード・スキンを全解放します"
)
public class CosmeticCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        String sub = args.get(0).trim().toLowerCase();

        if (sub.equals("card")) {
            int cardId = Utils.parseSafeInt(args.get(1));
            if (cardId <= 0) {
                args.sendMessage("使い方: /cosmetic card <カードID>（例: /cosmetic card 253003 で「幻月・フーフー」装着）");
                return;
            }
            int ret = target.getPriorityAManager().setPersonalCard(cardId);
            if (ret == 0) {
                target.sendPacket(new PacketGetPlayerBoardDataScRsp(target));
                args.sendMessage("プロフィールカードを「" + JpTextMapCatalog.getItemName(cardId) + " (ID:" + cardId + ")」に変更しました！");
            } else {
                args.sendMessage("カードID " + cardId + " は無効です。/id カード card で一覧を確認できます。");
            }
            return;
        }

        if (sub.equals("frame")) {
            String raw = args.get(1).trim().toLowerCase();
            if (raw.equals("off") || raw.equals("0") || raw.equals("none")) {
                target.setHeadIconFrame(0);
                target.sendPacket(new PacketGetPlayerBoardDataScRsp(target));
                target.sendPacket(new PacketPlayerSyncScNotify(target.getUnlocks()));
                args.sendMessage("アイコンフレームを外しました。");
                return;
            }
            int frameId = Utils.parseSafeInt(raw);
            var validFrames = PriorityAGameData.get().validHeadFrameIds();
            if (!validFrames.contains(frameId)) {
                args.sendMessage("使い方: /cosmetic frame <226001 | 226002 | 226003 | 226004 | off>");
                return;
            }
            target.getUnlocks().addHeadIconFrame(frameId);
            target.setHeadIconFrame(frameId);
            target.sendPacket(new PacketGetPlayerBoardDataScRsp(target));
            target.sendPacket(new PacketPlayerSyncScNotify(target.getUnlocks()));
            args.sendMessage("アイコンフレームを ID:" + frameId + " に変更しました！");
            return;
        }

        int themes = 0, cases = 0, bubbles = 0, icons = 0, frames = 0, outfits = 0, skins = 0, cards = 0;
        var paData = PriorityAGameData.get();

        for (var ex : GameData.getPhoneThemeExcelMap().values()) {
            target.getUnlocks().addPhoneTheme(ex.getId());
            themes++;
        }
        for (int caseId : paData.validPhoneCaseIds()) {
            target.getUnlocks().addPhoneCase(caseId);
            cases++;
        }
        for (var ex : GameData.getChatBubbleExcelMap().values()) {
            target.getUnlocks().addChatBubble(ex.getId());
            bubbles++;
        }
        for (var ex : GameData.getPlayerIconExcelMap().values()) {
            target.getUnlocks().addHeadIcon(ex.getId());
            icons++;
        }
        for (int frameId : paData.validHeadFrameIds()) {
            target.getUnlocks().addHeadIconFrame(frameId);
            frames++;
        }
        if (target.getHeadIconFrame() <= 0 && !paData.validHeadFrameIds().isEmpty()) {
            int defaultFrame = paData.validHeadFrameIds().contains(226004) ? 226004 : paData.validHeadFrameIds().iterator().next();
            target.setHeadIconFrame(defaultFrame);
        }
        for (int outfitItemId : paData.validPlayerOutfitItemIds()) {
            target.getUnlocks().addPlayerOutfit(outfitItemId);
            outfits++;
        }
        for (var ex : GameData.getAvatarSkinExcelMap().values()) {
            target.getUnlocks().addAvatarSkin(ex.getId());
            skins++;
        }
        cards = target.getPriorityAManager().unlockAllPersonalCards();

        // Sync incrementally via PlayerSyncScNotify (HeadIconFrame + PlayerOutfit material_list) FIRST,
        // then GetPlayerBoardDataScRsp (HeadIcon + PersonalCard + HeadFrameInfo).
        // NEVER send unsolicited GetBagScRsp mid-session because client InventoryModule._OnCmdGetBagScRsp
        // calls _ClearExceptVirtualItems() and wipes all HeadIcon (505) and PersonalCard (516) items!
        target.sendPacket(new PacketPlayerSyncScNotify(target.getUnlocks()));
        target.sendPacket(new PacketGetPlayerBoardDataScRsp(target));
        target.sendPacket(new PacketGetPhoneDataScRsp(target));
        target.sendPacket(new PacketGetAvatarDataScRsp(target));

        args.sendMessage("装飾アイテムをすべて解放しました！\n"
                + "・スマホ壁紙: " + themes + "種 / スマホケース: " + cases + "種 / チャット吹き出し: " + bubbles + "種\n"
                + "・アイコン: " + icons + "種 / アイコンフレーム: " + frames + "種（現在装備: " + target.getHeadIconFrame() + "）\n"
                + "・開拓コーデ: " + outfits + "種 / プロフィールカード: " + cards + "種 / スキン: " + skins + "種\n"
                + "※アイコンフレーム変更: /cosmetic frame <226001-226004|off>");
    }
}
