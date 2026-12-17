package emu.lunarcore.command.commands;

import java.util.List;
import java.util.Locale;

import emu.lunarcore.Config;
import emu.lunarcore.LunarCore;
import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.account.Account;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.game.ClientLuaToolkit;

@Command(
        label = "announce",
        aliases = {"broadcast", "notice", "telop"},
        permission = "admin.announce",
        requireTarget = false,
        desc = "/announce [秒数] <メッセージ> | /announce clear - 接続中の全プレイヤー画面上部に全体テロップを配信します（管理者限定）"
)
public class AnnounceCommand implements CommandHandler {

    public static boolean isAuthorizedSender(Player sender) {
        if (sender == null) {
            return true; // Server console
        }
        Account account = sender.getAccount();
        if (account != null && account.getPermissions() != null) {
            if (account.getPermissions().contains("admin.announce")
                    || account.getPermissions().contains("admin.*")
                    || account.getPermissions().contains("*")) {
                return true;
            }
        }
        Config cfg = LunarCore.getConfig();
        List<Integer> adminUids = (cfg != null && cfg.getRegisterBridge() != null)
                ? cfg.getRegisterBridge().getAdminUids()
                : null;
        if (adminUids != null && !adminUids.isEmpty()) {
            return adminUids.contains(sender.getUid());
        }
        return account != null && account.hasPermission("admin.announce");
    }

    @Override
    public void execute(CommandArgs args) {
        if (!isAuthorizedSender(args.getSender())) {
            args.sendMessage("全体テロップ配信は管理者（コンソール・adminUids・admin.announce権限）のみ実行できます。");
            return;
        }

        String raw = args.getRaw() == null ? "" : args.getRaw().trim();
        if (raw.isEmpty()) {
            args.sendMessage("使い方: /announce [表示秒数(1-60)] <メッセージ> ／ /announce clear");
            return;
        }

        String low = raw.toLowerCase(Locale.ROOT);
        if (low.equals("clear") || low.equals("off") || low.equals("hide")) {
            int count = ClientLuaToolkit.broadcastAnnouncementClear();
            args.sendMessage("接続中の " + count + " 名の表示中テロップを消去しました。");
            return;
        }

        int duration = ClientLuaToolkit.DEFAULT_ANNOUNCE_SECONDS;
        String message = raw;
        int firstSpace = raw.indexOf(' ');
        if (firstSpace > 0) {
            String firstToken = raw.substring(0, firstSpace).trim();
            String rest = raw.substring(firstSpace + 1).trim();
            if (!rest.isEmpty() && firstToken.matches("\\d{1,3}s?")) {
                try {
                    int parsed = Integer.parseInt(firstToken.replace("s", ""));
                    duration = ClientLuaToolkit.clampAnnounceSeconds(parsed);
                    message = rest;
                } catch (NumberFormatException ignored) {
                }
            }
        }

        if (message.length() > 240) {
            message = message.substring(0, 240);
        }

        int delivered = ClientLuaToolkit.broadcastAnnouncement("BASSAPS お知らせ", message, duration);
        args.sendMessage("全体テロップを配信しました（対象: " + delivered + " 名 / " + duration + " 秒）: " + message);
    }
}
