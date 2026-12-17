package emu.lunarcore.server.http.handlers;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.NotNull;

import emu.lunarcore.HotfixData;
import emu.lunarcore.HotfixData.HotfixEntry;
import emu.lunarcore.LunarCore;
import emu.lunarcore.server.http.HotfixAutoFetcher;
import io.javalin.http.Context;
import io.javalin.http.Handler;

/**
 * Streams official hotfix CDN assets (/design_data/*, /asb/*, /lua/*, /ifix/*)
 * when a local launcher proxy redirects *.starrails.com / *.bhsr.com to LunarCore.
 * Only requests whose path is strictly under an active allowlisted hotfix URL in
 * hotfix.json are forwarded (no open proxy).
 */
public class HotfixCdnProxyHandler implements Handler {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    private static final String[] FORWARDED_RESPONSE_HEADERS = {
            "Content-Type",
            "Content-Length",
            "Content-Range",
            "Accept-Ranges",
            "ETag",
            "Last-Modified"
    };

    public static URI resolveUpstreamUri(HotfixData hotfix, String requestPath) {
        if (hotfix == null || requestPath == null || !requestPath.startsWith("/")) {
            return null;
        }
        if (requestPath.contains("..") || requestPath.contains("\\") || requestPath.contains("//")) {
            return null;
        }
        for (int i = 0; i < requestPath.length(); i++) {
            char c = requestPath.charAt(i);
            if (c < 0x21 || c > 0x7E) {
                return null;
            }
        }

        List<String> candidates = collectConfiguredBaseUrls(hotfix);
        for (String baseUrl : candidates) {
            if (!HotfixAutoFetcher.isAllowedHotfixCdnUrl(baseUrl)) {
                continue;
            }
            try {
                URI baseUri = URI.create(baseUrl.trim());
                String basePath = baseUri.getPath();
                if (basePath == null || basePath.isBlank()) {
                    continue;
                }
                while (basePath.endsWith("/") && basePath.length() > 1) {
                    basePath = basePath.substring(0, basePath.length() - 1);
                }
                if (requestPath.equals(basePath) || requestPath.startsWith(basePath + "/")) {
                    String authority = baseUri.getPort() > 0
                            ? baseUri.getHost() + ":" + baseUri.getPort()
                            : baseUri.getHost();
                    return URI.create(baseUri.getScheme() + "://" + authority + requestPath);
                }
            } catch (Exception ignored) {
                // Ignore malformed config URLs
            }
        }
        return null;
    }

    private static List<String> collectConfiguredBaseUrls(HotfixData hotfix) {
        List<String> urls = new ArrayList<>();
        synchronized (hotfix) {
            addIfPresent(urls, hotfix.exResourceUrl);
            addIfPresent(urls, hotfix.luaUrl);
            addIfPresent(urls, hotfix.assetBundleUrl);
            addIfPresent(urls, hotfix.baseAssetBundleUrl);
            addIfPresent(urls, hotfix.ifixUrl);
            if (hotfix.versions != null) {
                for (HotfixEntry entry : hotfix.versions.values()) {
                    if (entry == null) continue;
                    addIfPresent(urls, entry.exResourceUrl);
                    addIfPresent(urls, entry.luaUrl);
                    addIfPresent(urls, entry.assetBundleUrl);
                    addIfPresent(urls, entry.baseAssetBundleUrl);
                    addIfPresent(urls, entry.ifixUrl);
                }
            }
        }
        return urls;
    }

    private static void addIfPresent(List<String> urls, String value) {
        if (value != null && !value.isBlank() && !urls.contains(value)) {
            urls.add(value);
        }
    }

    @Override
    public void handle(@NotNull Context ctx) throws Exception {
        URI upstream = resolveUpstreamUri(LunarCore.getHotfixData(), ctx.path());
        if (upstream == null) {
            ctx.status(404).result("not found");
            return;
        }

        boolean isHead = "HEAD".equalsIgnoreCase(ctx.method().name());
        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder(upstream)
                .timeout(Duration.ofSeconds(60))
                .header("User-Agent", "UnityPlayer/2019.4.34f1");

        String range = ctx.header("Range");
        if (range != null && range.matches("^bytes=[0-9, -]{1,64}$")) {
            reqBuilder.header("Range", range);
        }
        if (isHead) {
            reqBuilder.method("HEAD", HttpRequest.BodyPublishers.noBody());
        } else {
            reqBuilder.GET();
        }

        HttpResponse<InputStream> resp = HTTP.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = resp.body()) {
            ctx.status(resp.statusCode());
            for (String headerName : FORWARDED_RESPONSE_HEADERS) {
                resp.headers().firstValue(headerName).ifPresent(v -> ctx.header(headerName, v));
            }
            if (!isHead && in != null) {
                OutputStream out = ctx.outputStream();
                byte[] buf = new byte[65536];
                int read;
                while ((read = in.read(buf)) != -1) {
                    out.write(buf, 0, read);
                }
                out.flush();
            }
        }
    }
}
