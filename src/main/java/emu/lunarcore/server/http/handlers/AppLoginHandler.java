package emu.lunarcore.server.http.handlers;

import org.jetbrains.annotations.NotNull;

import emu.lunarcore.LunarCore;
import emu.lunarcore.game.account.Account;
import emu.lunarcore.game.account.AccountHelper;
import emu.lunarcore.server.http.objects.NewLoginReqJson;
import emu.lunarcore.server.http.objects.NewLoginResJson;
import emu.lunarcore.server.http.objects.NewLoginResJson.VerifyData;
import emu.lunarcore.util.JsonUtils;
import io.javalin.http.ContentType;
import io.javalin.http.Context;
import io.javalin.http.Handler;

public class AppLoginHandler implements Handler {

    public AppLoginHandler() {

    }

    @Override
    public void handle(@NotNull Context ctx) throws Exception {
        NewLoginResJson res = new NewLoginResJson();
        NewLoginReqJson req = JsonUtils.decode(ctx.body(), NewLoginReqJson.class);

        if (req == null) {
            res.retcode = -202;
            res.message = "Error logging in";
            send(ctx, res);
            return;
        }

        Account account = null;

        if (req.account != null && !req.account.isBlank() && req.account.length() <= 320
                && req.password != null && !req.password.isEmpty() && req.password.length() <= 128) {
            Account candidate = AccountHelper.findByUsernameOrEmail(req.account);
            if (candidate != null && candidate.hasPassword() && candidate.verifyPassword(req.password)) {
                account = candidate;
            }
        }

        if (account == null) {
            String accountName = LunarCore.getConfig().getLoginOptions().accountName;
            if (accountName == null || accountName.isBlank()) {
                accountName = "player";
            }
            account = LunarCore.getAccountDatabase().getObjectByField(Account.class, "username", accountName);
            if (account == null && LunarCore.getConfig().getServerOptions().autoCreateAccount) {
                account = AccountHelper.createAccount(accountName, null, 0);
            }
        }

        if (account != null) {
            res.retcode = 0;
            res.message = "OK";
            res.data = new VerifyData(account.getUid(), account.getEmail(), account.generateDispatchTokenV2());
        } else {
            res.retcode = -201;
            res.message = "Account not found.";
        }

        send(ctx, res);
    }

    private static void send(Context ctx, NewLoginResJson res) {
        ctx.contentType(ContentType.APPLICATION_JSON);
        ctx.result(JsonUtils.encode(res));
    }

}
