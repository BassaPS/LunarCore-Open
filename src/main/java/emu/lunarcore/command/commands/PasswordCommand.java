package emu.lunarcore.command.commands;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.account.Account;
import emu.lunarcore.game.account.AccountHelper;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.http.srtools.SrToolsAuth;

@Command(
        label = "password",
        aliases = {"passwd", "srpass"},
        permission = "",
        desc = "/password <新しいパスワード> - アカウント＆SRTools共通パスワードを設定します（4文字以上・空白不可）"
)
public class PasswordCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player sender = args.getSender();
        if (sender == null || sender.getAccount() == null) {
            args.sendMessage("コンソールからは /account password <ユーザー名> <新しいパスワード> を使用してください。");
            return;
        }

        String raw = args.getRaw() == null ? "" : args.getRaw().trim();
        if (raw.isEmpty()) {
            args.sendMessage("使い方: /password <新しいパスワード>\n※ 4文字以上・空白なしで指定してください（アカウント＆SRTools共通になります）。");
            return;
        }
        if (raw.length() < SrToolsAuth.MIN_PASSWORD_LENGTH || raw.length() > SrToolsAuth.MAX_PASSWORD_LENGTH) {
            args.sendMessage("パスワードは " + SrToolsAuth.MIN_PASSWORD_LENGTH + "〜" + SrToolsAuth.MAX_PASSWORD_LENGTH + " 文字で指定してください。");
            return;
        }
        for (int i = 0; i < raw.length(); i++) {
            if (Character.isWhitespace(raw.charAt(i))) {
                args.sendMessage("パスワードに空白は使用できません。");
                return;
            }
        }

        Account account = sender.getAccount();
        AccountHelper.setAccountPassword(account, raw);
        args.sendMessage(
                "アカウント＆SRTools共通パスワードを更新しました！\n"
              + "SRTools 接続時は ユーザー名: " + sender.getUid() + "（または " + account.getUsername() + "）、パスワード: 今設定したパスワード を使用してください。"
        );
    }
}
