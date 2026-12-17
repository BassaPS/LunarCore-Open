package emu.lunarcore.command.commands;

import emu.lunarcore.GameConstants;
import emu.lunarcore.LunarCore;
import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.util.Utils;

@Command(
        label = "stamina",
        aliases = {"tp", "ap"},
        permission = "player.give",
        requireTarget = true,
        desc = "/stamina [数値 | full | on | off] - 開拓力の確認・変更・消費ON/OFF切替を行います"
)
public class StaminaCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        String arg = args.get(0).trim().toLowerCase();

        if (arg.isEmpty()) {
            boolean spend = LunarCore.getConfig().getServerOptions().spendStamina;
            args.sendMessage("現在の開拓力: " + target.getStamina() + " / " + GameConstants.MAX_STAMINA
                    + "（予備: " + target.getStaminaReserve() + "）\n開拓力消費設定: " + (spend ? "ON（消費する）" : "OFF（減らない）")
                    + "\n使い方: /stamina full | /stamina <数値> | /stamina on | /stamina off");
            return;
        }

        if (arg.equals("on") || arg.equals("true")) {
            LunarCore.getConfig().getServerOptions().spendStamina = true;
            args.sendMessage("開拓力の消費を ON に切り替えました（戦闘・花萼等で消費されます）。");
            return;
        }
        if (arg.equals("off") || arg.equals("false")) {
            LunarCore.getConfig().getServerOptions().spendStamina = false;
            args.sendMessage("開拓力の消費を OFF に切り替えました（開拓力が減らなくなります）。");
            return;
        }

        int desired = arg.equals("full") || arg.equals("max")
                ? GameConstants.MAX_STAMINA
                : Utils.parseSafeInt(arg);
        if (!arg.equals("0") && !arg.equals("full") && !arg.equals("max") && desired <= 0) {
            args.sendMessage("使い方: /stamina [数値 | full | on | off]");
            return;
        }
        desired = Math.max(0, Math.min(desired, 2400));
        int delta = desired - target.getStamina();
        if (delta != 0) {
            target.addStamina(delta);
            target.save();
        }
        args.sendMessage("開拓力を " + target.getStamina() + " に設定しました。");
    }
}
