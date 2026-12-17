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
        // Setup response
        LoginResJson res = new LoginResJson();

        // Parse request
        LoginAccountReqJson req = JsonUtils.decode(ctx.body(), LoginAccountReqJson.class);

        // Validate
        if (req == null) {
            res.retcode = -202;
            res.message = "Error logging in";
            ctx.contentType(ContentType.APPLICATION_JSON);
            ctx.result(JsonUtils.encode(res));
            return;
        }

        // Login - Support launcher token when client sends RSA-encrypted credentials
        Account account = null;
        String launcherToken = ctx.header(RegisterBridgeApi.LAUNCHER_TOKEN_HEADER);
        if (req.is_crypto && launcherToken != null && !launcherToken.isBlank()
                && LunarCore.getConfig().getRegisterBridge().isAllowLauncherTokenLogin()) {
            var auth = RegisterBridgeApi.verifyLauncherToken(launcherToken);
            if (!auth.valid()) {
                res.retcode = -202;
                res.message = "Launcher session expired or invalid.";
                ctx.contentType(ContentType.APPLICATION_JSON);
                ctx.result(JsonUtils.encode(res));
                return;
            }
            account = RegisterBridgeApi.findAccountByGameUid(auth.uid());
            if (account == null) {
                res.retcode = -201;
                res.message = "Username not found.";
            } else {
                res.retcode = 0;
                res.message = "OK";
                res.data = new VerifyData(account.getUid(), account.getEmail(), account.generateDispatchToken());
            }
            ctx.contentType(ContentType.APPLICATION_JSON);
            ctx.result(JsonUtils.encode(res));
            return;
        }

        // Login - Get account data (supports username or registered email)
        account = AccountHelper.findByUsernameOrEmail(req.account);

        if (account == null) {
            // Auto create an account for the player if allowed in the config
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

        // Send result
        ctx.contentType(ContentType.APPLICATION_JSON);
        ctx.result(JsonUtils.encode(res));
    }

}
