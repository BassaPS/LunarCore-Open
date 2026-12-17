package emu.lunarcore.command.commands;

import emu.lunarcore.GameConstants;
import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.player.PlayerGender;
import emu.lunarcore.server.packet.send.PacketGetBasicInfoScRsp;

@Command(label = "gender", permission = "player.gender", requireTarget = true, desc = "/gender {male | female | 男 | 女} - 主人公の性別を切り替えます")
public class GenderCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        String gender = args.get(0).trim().toLowerCase();
        int genderVal = switch (gender) {
            case "m", "male", "boy", "man", "1", "男", "穹" -> 1;
            case "f", "female", "girl", "woman", "2", "女", "星" -> 2;
            default -> 0;
        };

        if (genderVal == 0) {
            args.sendMessage("使い方: /gender male（男） または /gender female（女）");
            return;
        }
        var res = target.getPriorityAManager().setPlayerGender(genderVal);
        if (res.retcode() != 0) {
            args.sendMessage("性別の変更に失敗しました。");
            return;
        }
        target.sendPacket(new PacketGetBasicInfoScRsp(target));
        args.sendMessage("主人公の性別を「" + (genderVal == 1 ? "男性（穹）" : "女性（星）") + "」に変更しました！（再ログインで完全反映）");
    }
}