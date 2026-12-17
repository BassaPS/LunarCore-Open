package emu.lunarcore.command.commands;

import emu.lunarcore.LunarCore;
import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;

@Command(
        label = "help",
        aliases = {"cmds", "command", "list", "?"},
        permission = "player.help",
        desc = "/help [command] - Shows available commands and usage"
)
public class HelpCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        String sub = args.get(0).trim().toLowerCase();

        if (!sub.isEmpty() && !sub.equals("all")) {
            var handler = LunarCore.getCommandManager().getCommands().get(sub);
            if (handler == null) {
                args.sendMessage("Unknown command: " + sub + ". Use /help to list commands.");
                return;
            }
            Command cmd = handler.getData();
            String aliases = cmd.aliases().length > 0 ? " (aliases: " + String.join(", ", cmd.aliases()) + ")" : "";
            args.sendMessage("/" + cmd.label() + aliases + "\n" + cmd.desc());
            return;
        }

        var sb = new StringBuilder("Available commands:\n");
        var labels = LunarCore.getCommandManager().getLabels().keySet().stream().sorted().toList();
        int count = 0;
        for (var label : labels) {
            Command cmd = LunarCore.getCommandManager().getLabels().get(label).getClass().getAnnotation(Command.class);
            if (cmd == null || !LunarCore.getCommandManager().checkPermission(args.getSender(), cmd)) continue;
            sb.append("/").append(cmd.label());
            if (cmd.aliases().length > 0) sb.append(" (").append(String.join("/", cmd.aliases())).append(")");
            sb.append(" - ").append(cmd.desc()).append("\n");
            count++;
            if (count % 12 == 0) {
                args.sendMessage(sb.toString().trim());
                sb.setLength(0);
            }
        }
        if (sb.length() > 0) {
            args.sendMessage(sb.toString().trim());
        }
    }

}
