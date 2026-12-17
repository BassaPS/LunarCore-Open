package emu.lunarcore.command.commands;

import emu.lunarcore.LunarCore;
import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.account.Account;
import emu.lunarcore.game.account.AccountHelper;
import emu.lunarcore.server.http.srtools.SrToolsAuth;
import emu.lunarcore.util.Utils;

@Command(label = "account", permission = "admin.account", desc = "/account {create | delete | password} <username> [reservedUid|password] [password]. アカウント作成・削除・共通パスワード設定")
public class AccountCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        String raw = args.getRaw() == null ? "" : args.getRaw().trim();
        String[] parts = raw.isEmpty() ? new String[0] : raw.split("\\s+", 4);
        if (parts.length < 2) {
            args.sendMessage("使い方: /account {create|delete|password} <username> ...");
            return;
        }
        
        String command = parts[0].toLowerCase();
        String username = parts[1];

        switch (command) {
            case "create" -> {
                int reservedUid = 0;
                String password = null;
                if (parts.length >= 3) {
                    int parsed = Utils.parseSafeInt(parts[2]);
                    if (parsed > 0) {
                        reservedUid = parsed;
                        if (parts.length >= 4) password = parts[3];
                    } else {
                        password = parts[2];
                    }
                }
                if (password != null && (password.length() < SrToolsAuth.MIN_PASSWORD_LENGTH || password.length() > SrToolsAuth.MAX_PASSWORD_LENGTH)) {
                    args.sendMessage("パスワードは " + SrToolsAuth.MIN_PASSWORD_LENGTH + "〜" + SrToolsAuth.MAX_PASSWORD_LENGTH + " 文字で指定してください。");
                    return;
                }
                if (AccountHelper.createAccount(username, password, reservedUid) != null) {
                    args.sendMessage(password != null ? "アカウントを作成し共通パスワードを設定しました。" : "アカウントを作成しました。");
                } else {
                    args.sendMessage("そのアカウントは既に存在します。");
                }
            }
            case "delete" -> {
                if (AccountHelper.deleteAccount(username)) {
                    args.sendMessage("アカウントを削除しました。");
                } else {
                    args.sendMessage("アカウントが見つかりません。");
                }
            }
            case "password" -> {
                if (parts.length < 3 || parts[2].isEmpty()) {
                    args.sendMessage("使い方: /account password <username> <新しいパスワード>");
                    return;
                }
                String newPassword = parts[2];
                if (parts.length >= 4 || newPassword.length() < SrToolsAuth.MIN_PASSWORD_LENGTH || newPassword.length() > SrToolsAuth.MAX_PASSWORD_LENGTH) {
                    args.sendMessage("パスワードは空白なし・" + SrToolsAuth.MIN_PASSWORD_LENGTH + "〜" + SrToolsAuth.MAX_PASSWORD_LENGTH + " 文字で指定してください。");
                    return;
                }
                Account account = LunarCore.getAccountDatabase().getObjectByField(Account.class, "username", username);
                if (account == null) {
                    args.sendMessage("アカウントが見つかりません: " + username);
                    return;
                }
                AccountHelper.setAccountPassword(account, newPassword);
                args.sendMessage("アカウント「" + username + "」のアカウント＆SRTools共通パスワードを更新しました。");
            }
            default -> args.sendMessage("使い方: /account {create|delete|password} <username> ...");
        }
    }

}
