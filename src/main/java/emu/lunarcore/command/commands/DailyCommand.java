package emu.lunarcore.command.commands;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.util.Utils;

@Command(label = "daily", permission = "player.daily", requireTarget = true,
        desc = "/daily <status|add <points>>")
public final class DailyCommand implements CommandHandler {
    @Override
    public void execute(CommandArgs args) {
        var player = args.getTarget();
        var mgr = player.getActivityManager();
        String sub = args.get(0);
        if (sub == null || sub.isEmpty() || "status".equalsIgnoreCase(sub)) {
            args.sendMessage("DailyActive day=" + mgr.getProgress().dailyResetDay
                    + " point=" + mgr.getDailyActivePoint()
                    + " claimedLevels=" + mgr.getProgress().claimedDailyActiveLevels
                    + " finishedQuests=" + mgr.getProgress().finishedQuestIds.size()
                    + " clearedTrials=" + mgr.getProgress().clearedTrialStageIds.size());
            return;
        }
        if ("add".equalsIgnoreCase(sub)) {
            int delta = Utils.parseSafeInt(args.get(1));
            if (delta <= 0) {
                args.sendMessage("Points must be positive.");
                return;
            }
            mgr.addDailyActivePoint(delta);
            args.sendMessage("DailyActive point is now " + mgr.getDailyActivePoint());
            return;
        }
        args.sendMessage("Usage: /daily <status|add <points>>");
    }
}
