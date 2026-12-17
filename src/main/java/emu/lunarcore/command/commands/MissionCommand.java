package emu.lunarcore.command.commands;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.util.Utils;

@Command(label = "mission", permission = "player.mission", requireTarget = true,
        desc = "/mission <status|enable|disable|accept <id>|finish <id>|track <id>>")
public final class MissionCommand implements CommandHandler {
    @Override
    public void execute(CommandArgs args) {
        var player = args.getTarget();
        var mgr = player.getMissionManager();
        var p = mgr.getProgress();
        String sub = args.get(0);
        if (sub == null || sub.isEmpty() || "status".equalsIgnoreCase(sub)) {
            args.sendMessage("Mission enabled=" + p.missionEnabled
                    + " track=" + p.trackMissionId
                    + " active=" + p.acceptedMainMissionIds.size()
                    + " finishedMain=" + p.finishedMainMissionIds.size()
                    + " finishedSub=" + p.finishedSubMissionIds.size()
                    + " storyLines=" + mgr.getUnfinishedStoryLineIds().size());
            return;
        }
        switch (sub.toLowerCase()) {
            case "enable", "start" -> {
                mgr.setEnabled(true);
                args.sendMessage("Story mission mode enabled for player " + player.getUid());
            }
            case "disable" -> {
                mgr.setEnabled(false);
                args.sendMessage("Story mission mode disabled (free-play unlock mode) for player " + player.getUid());
            }
            case "accept" -> {
                int id = Utils.parseSafeInt(args.get(1));
                boolean ok = mgr.acceptMainMission(id);
                args.sendMessage(ok ? "Accepted main mission " + id : "Invalid main mission ID: " + id);
            }
            case "finish" -> {
                int id = Utils.parseSafeInt(args.get(1));
                var rewards = mgr.finishMainMission(id);
                args.sendMessage("Finished main mission " + id + " (granted " + rewards.size() + " reward items, next track=" + p.trackMissionId + ")");
            }
            case "track" -> {
                int id = Utils.parseSafeInt(args.get(1));
                boolean ok = mgr.setTrackMission(id);
                args.sendMessage(ok ? "Tracking main mission " + id : "Invalid main mission ID: " + id);
            }
            default -> args.sendMessage("Usage: /mission <status|enable|disable|accept <id>|finish <id>|track <id>>");
        }
    }
}
