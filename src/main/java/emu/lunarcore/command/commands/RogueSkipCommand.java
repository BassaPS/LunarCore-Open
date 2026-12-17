package emu.lunarcore.command.commands;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;

@Command(label = "rogueskip", permission = "player.teleport", requireTarget = true,
        desc = "/rogueskip. Skip an unsupported empty Classic Encounter without rewards or earned clear credit.")
public final class RogueSkipCommand implements CommandHandler {
    @Override public void execute(CommandArgs args) {
        boolean skipped = args.getTarget().getRogueManager().skipUnsupportedEncounter();
        args.sendMessage(skipped ? "Encounter skipped without rewards; the next-area exit is open. This run will not earn a first clear."
                : "Cannot skip: requires an active empty unsupported Classic Encounter, outside battle and pending choices.");
    }
}
