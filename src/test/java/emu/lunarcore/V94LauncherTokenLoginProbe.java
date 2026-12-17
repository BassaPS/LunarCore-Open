package emu.lunarcore;

import com.sun.net.httpserver.HttpServer;
import emu.lunarcore.Config.RegisterBridgeOptions;
import emu.lunarcore.server.http.handlers.RegisterBridgeApi;
import emu.lunarcore.server.http.handlers.RegisterBridgeApi.LauncherAuthResult;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;

public final class V94LauncherTokenLoginProbe {
    private static int checks = 0;

    private static void expect(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError("FAILED: " + label);
        }
        checks++;
    }

    public static void main(String[] args) throws Exception {
        String validToken = "a".repeat(64);
        String invalidToken = "b".repeat(64);

        expect(RegisterBridgeApi.isValidLauncherTokenFormat(validToken), "64-hex token accepted");
        expect(!RegisterBridgeApi.isValidLauncherTokenFormat("short"), "short token rejected");
        expect(!RegisterBridgeApi.isValidLauncherTokenFormat("A".repeat(64)), "uppercase hex rejected");
        expect(!RegisterBridgeApi.isValidLauncherTokenFormat("z".repeat(64)), "non-hex rejected");
        expect(!RegisterBridgeApi.isValidLauncherTokenFormat(validToken + "\r\nX-Injected: 1"), "CRLF injection rejected");

        // Verify URI security rules
        RegisterBridgeOptions httpsOpts = new RegisterBridgeOptions();
        URI defaultUri = RegisterBridgeApi.resolveLauncherVerifyUri(httpsOpts);
        expect(defaultUri != null && "https".equals(defaultUri.getScheme()) && "register.bassaps.com".equals(defaultUri.getHost()),
                "default verify URL is https://register.bassaps.com/api/launcher/me");

        RegisterBridgeOptions plainRemote = new RegisterBridgeOptions();
        plainRemote.launcherAuthVerifyUrl = "http://example.com/api/launcher/me";
        expect(RegisterBridgeApi.resolveLauncherVerifyUri(plainRemote) == null, "plain HTTP non-loopback rejected");

        RegisterBridgeOptions userInfoUri = new RegisterBridgeOptions();
        userInfoUri.launcherAuthVerifyUrl = "https://user:pass@register.bassaps.com/api/launcher/me";
        expect(RegisterBridgeApi.resolveLauncherVerifyUri(userInfoUri) == null, "URI with userInfo rejected");

        // Start a mock /api/launcher/me server on loopback
        HttpServer mock = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        try {
            mock.createContext("/api/launcher/me", exchange -> {
                String auth = exchange.getRequestHeaders().getFirst("Authorization");
                byte[] out;
                int code;
                if (("Bearer " + validToken).equals(auth)) {
                    code = 200;
                    out = "{\"user\":{\"id\":\"10042\",\"name\":\"UID 10042\",\"role\":\"user\"}}".getBytes(StandardCharsets.UTF_8);
                } else {
                    code = 401;
                    out = "{\"error\":\"invalid_credentials\"}".getBytes(StandardCharsets.UTF_8);
                }
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(code, out.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(out);
                }
            });
            mock.start();
            int port = mock.getAddress().getPort();

            RegisterBridgeOptions localOpts = new RegisterBridgeOptions();
            localOpts.launcherAuthVerifyUrl = "http://127.0.0.1:" + port + "/api/launcher/me";
            expect(RegisterBridgeApi.resolveLauncherVerifyUri(localOpts) != null, "loopback HTTP verify URL accepted for tests");

            LauncherAuthResult ok = RegisterBridgeApi.verifyLauncherToken(validToken, localOpts);
            expect(ok.valid() && ok.uid() == 10042 && "ok_remote".equals(ok.reason()), "valid token resolves uid=10042");

            LauncherAuthResult denied = RegisterBridgeApi.verifyLauncherToken(invalidToken, localOpts);
            expect(!denied.valid() && denied.uid() == 0 && "unauthorized".equals(denied.reason()), "invalid token rejected as unauthorized");

            LauncherAuthResult malformed = RegisterBridgeApi.verifyLauncherToken("not-a-token", localOpts);
            expect(!malformed.valid() && "invalid_token_format".equals(malformed.reason()), "malformed token rejected without network");
        } finally {
            mock.stop(0);
        }

        // Portal admin UID fail-closed check
        RegisterBridgeOptions defaultAdminOpts = new RegisterBridgeOptions();
        expect(!RegisterBridgeApi.isPortalAdminUid(10001, defaultAdminOpts), "admin defaults to false");
        defaultAdminOpts.adminUids = java.util.List.of(10001);
        expect(RegisterBridgeApi.isPortalAdminUid(10001, defaultAdminOpts), "explicit adminUid granted");
        expect(!RegisterBridgeApi.isPortalAdminUid(10002, defaultAdminOpts), "other UID remains non-admin");

        // Admin API key fail-closed check
        RegisterBridgeOptions adminKeyOpts = new RegisterBridgeOptions();
        expect(!RegisterBridgeApi.isValidAdminApiKey("", adminKeyOpts), "empty adminApiKey rejects empty input");
        expect(!RegisterBridgeApi.isValidAdminApiKey("any-key", adminKeyOpts), "empty adminApiKey rejects any input");
        adminKeyOpts.adminApiKey = "test-admin-key-v94";
        expect(!RegisterBridgeApi.isValidAdminApiKey("wrong-key", adminKeyOpts), "wrong adminApiKey rejected");
        expect(RegisterBridgeApi.isValidAdminApiKey("test-admin-key-v94", adminKeyOpts), "matching adminApiKey accepted");

        System.out.println("V94_PROBE_PASS checks=" + checks);
    }
}
