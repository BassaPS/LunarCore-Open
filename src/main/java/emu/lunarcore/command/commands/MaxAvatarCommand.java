package emu.lunarcore.command.commands;

import java.util.ArrayList;
import java.util.List;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.command.JpTextMapCatalog;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.avatar.GameAvatar;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.packet.send.PacketPlayerSyncScNotify;
import emu.lunarcore.util.Utils;

@Command(
        label = "maxavatar",
        aliases = {"max", "buildmax"},
        permission = "player.avatar",
        requireTarget = true,
        desc = "/maxavatar [team | all | キャラID] - キャラを Lv.80・昇格6・6凸・軌跡MAX に一括育成します"
)
public class MaxAvatarCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        String mode = args.get(0).trim().toLowerCase();
        List<GameAvatar> list = new ArrayList<>();

        if (mode.isEmpty() || mode.equals("team") || mode.equals("lineup")) {
            if (target.getCurrentLineup() != null) {
                target.getCurrentLineup().forEachAvatar(list::add);
            }
        } else if (mode.equals("all")) {
            target.getAvatars().forEach(list::add);
        } else if (mode.equals("cur")) {
            var leader = target.getCurrentLeaderAvatar();
            if (leader != null) list.add(leader);
        } else {
            int avId = Utils.parseSafeInt(mode);
            var av = target.getAvatarById(avId);
            if (av != null) list.add(av);
        }

        if (list.isEmpty()) {
            args.sendMessage("対象キャラが見つかりません。使い方: /maxavatar [team | all | キャラID]");
            return;
        }

        for (GameAvatar av : list) {
            av.setLevel(80);
            av.setPromotion(av.getExcel() != null ? av.getExcel().getMaxPromotion() : 6);
            av.setRank(av.getExcel() != null ? av.getExcel().getMaxRank() : 6);
            int excelId = av.getExcelId();
            for (int anchorId = 1; anchorId <= 24; anchorId++) {
                var st = GameData.getAvatarSkilltree(excelId, av.getEnhanceId(), anchorId, 1);
                if (st != null) {
                    av.getSkillTree().put(anchorId, st.getMaxLevel());
                }
            }
            av.save();
        }
        if (mode.equals("all")) {
            for (var mp : target.getAvatars().getMultiPaths().values()) {
                mp.getData().setRank(mp.getExcel() != null ? mp.getExcel().getMaxRank() : 6);
                for (int anchorId = 1; anchorId <= 24; anchorId++) {
                    var st = GameData.getAvatarSkilltree(mp.getExcelId(), mp.getEnhanceId(), anchorId, 1);
                    if (st != null) {
                        mp.getSkillTree().put(anchorId, st.getMaxLevel());
                    }
                }
                mp.save();
            }
        }
        target.sendPacket(new PacketPlayerSyncScNotify(list));

        if (list.size() == 1) {
            int id = list.get(0).getAvatarId();
            args.sendMessage(JpTextMapCatalog.getAvatarName(id) + " (ID:" + id + ") を Lv.80・昇格6・6凸・軌跡MAX にしました！");
        } else {
            args.sendMessage(list.size() + " 体のキャラクターを Lv.80・昇格6・6凸・軌跡MAX にしました！");
        }
    }
}
