package emu.lunarcore.server.http.handlers;

import org.jetbrains.annotations.NotNull;

import emu.lunarcore.LunarCore;
import emu.lunarcore.game.account.Account;
import emu.lunarcore.game.account.AccountHelper;
import emu.lunarcore.server.http.objects.LoginAccountReqJson;
import emu.lunarcore.server.http.objects.LoginResJson;
import emu.lunarcore.server.http.objects.LoginResJson.VerifyData;
import emu.lunarcore.util.JsonUtils;
import io.javalin.http.ContentType;
import io.javalin.http.Context;
import io.javalin.http.Handler;

public class UsernameLoginHandler implements Handler {

    public UsernameLoginHandler() {

    }

    @Override
    public void handle(@NotNull Context ctx) throws Exception {
        LoginResJson res = new LoginResJson();
        LoginAccountReqJson req = JsonUtils.decode(ctx.body(), LoginAccountReqJson.class);

        if (req == null) {
            res.retcode = -202;
            res.message = "Error logging in";
            ctx.contentType(ContentType.APPLICATION_JSON);
            ctx.result(JsonUtils.encode(res));
            return;
        }

        Account account = AccountHelper.findByUsernameOrEmail(req.account);

        if (account == null) {
            if (LunarCore.getConfig().getServerOptions().autoCreateAccount) {
                account = AccountHelper.createAccount(req.account, null, 0);
            } else {
                res.retcode = -201;
                res.message = "Username not found.";
            }
        }

        if (account != null) {
            if (account.hasPassword() && !req.is_crypto && !account.verifyPassword(req.password)) {
                res.retcode = -202;
                res.message = "Invalid password.";
            } else {
                res.retcode = 0;
                res.message = "OK";
                res.data = new VerifyData(account.getUid(), account.getEmail(), account.generateDispatchToken());
            }
        }

        ctx.contentType(ContentType.APPLICATION_JSON);
        ctx.result(JsonUtils.encode(res));
    }

}
