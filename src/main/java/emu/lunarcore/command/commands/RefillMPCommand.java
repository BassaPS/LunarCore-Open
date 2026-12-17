package emu.lunarcore.command.commands;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;

@Command(label = "refill", aliases = {"rf", "mp", "refillmp"}, permission = "player.refill", requireTarget = true, desc = "/refill - 秘技ポイントを全回復します")
public class RefillMPCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        var lineup = args.getTarget().getCurrentLineup();
        lineup.addMp(lineup.getMaxMp());
        
        args.sendMessage("秘技ポイントを全回復しました！（" + lineup.getMp() + " / " + lineup.getMaxMp() + "）");
    }

}
