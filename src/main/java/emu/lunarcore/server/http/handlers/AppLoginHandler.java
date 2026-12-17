package emu.lunarcore.server.http.handlers;

import org.jetbrains.annotations.NotNull;

import emu.lunarcore.LunarCore;
import emu.lunarcore.game.account.Account;
import emu.lunarcore.game.account.AccountHelper;
import emu.lunarcore.server.http.handlers.RegisterBridgeApi.LauncherAuthResult;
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
        // Setup response
        NewLoginResJson res = new NewLoginResJson();

        // Parse request
        NewLoginReqJson req = JsonUtils.decode(ctx.body(), NewLoginReqJson.class);

        // Validate
        if (req == null) {
            res.retcode = -202;
            res.message = "Error logging in";
            send(ctx, res);
            return;
        }

        Account account = null;

        // 1. BassaPS Launcher authenticated session token (attached by launcher local proxy)
        String launcherToken = ctx.header(RegisterBridgeApi.LAUNCHER_TOKEN_HEADER);
        if (launcherToken != null && !launcherToken.isBlank()
                && LunarCore.getConfig().getRegisterBridge().isAllowLauncherTokenLogin()) {
            LauncherAuthResult auth = RegisterBridgeApi.verifyLauncherToken(launcherToken);
            if (!auth.valid()) {
                if (LunarCore.getConfig().getLogOptions().connections) {
                    LunarCore.getLogger().warn("[AppLogin] Launcher token rejected (reason={})", auth.reason());
                }
                res.retcode = -202;
                res.message = "Launcher session expired or invalid. Please sign in again in BassaPS Launcher.";
                send(ctx, res);
                return;
            }
            account = RegisterBridgeApi.findAccountByGameUid(auth.uid());
            if (account == null) {
                if (LunarCore.getConfig().getLogOptions().connections) {
                    LunarCore.getLogger().warn("[AppLogin] Launcher token uid={} has no matching account", auth.uid());
                }
                res.retcode = -201;
                res.message = "Account not found.";
                send(ctx, res);
                return;
            }
            if (LunarCore.getConfig().getLogOptions().connections) {
                LunarCore.getLogger().info("[AppLogin] Authenticated via launcher token (uid={})", auth.uid());
            }
        } else {
            // 2. Plaintext username/email + password login (non-RSA callers / direct API)
            if (req.account != null && !req.account.isBlank() && req.account.length() <= 320
                    && req.password != null && !req.password.isEmpty() && req.password.length() <= 128) {
                Account candidate = AccountHelper.findByUsernameOrEmail(req.account);
                if (candidate != null && candidate.hasPassword() && candidate.verifyPassword(req.password)) {
                    account = candidate;
                    if (LunarCore.getConfig().getLogOptions().connections) {
                        LunarCore.getLogger().info("[AppLogin] Authenticated via direct password login (accountUid={})", account.getUid());
                    }
                }
            }

            // 3. Local dev fallback only when autoCreateAccount is enabled
            if (account == null && LunarCore.getConfig().getServerOptions().autoCreateAccount) {
                String accountName = LunarCore.getConfig().getLoginOptions().accountName;
                if (accountName == null || accountName.isBlank()) {
                    accountName = "player";
                }
                account = LunarCore.getAccountDatabase().getObjectByField(Account.class, "username", accountName);
                if (account == null) {
                    account = AccountHelper.createAccount(accountName, null, 0);
                }
            } else if (account == null) {
                if (LunarCore.getConfig().getLogOptions().connections) {
                    LunarCore.getLogger().warn("[AppLogin] Rejected login: missing launcher auth token (autoCreateAccount=false)");
                }
                res.retcode = -202;
                res.message = "Please sign in with BassaPS Launcher before launching the game.";
            }
        }

        if (account != null) {
            res.retcode = 0;
            res.message = "OK";
            res.data = new VerifyData(account.getUid(), account.getEmail(), account.generateDispatchTokenV2());
        }

        send(ctx, res);
    }

    private static void send(Context ctx, NewLoginResJson res) {
        ctx.contentType(ContentType.APPLICATION_JSON);
        ctx.result(JsonUtils.encode(res));
    }

}
