package emu.lunarcore.server.http;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import emu.lunarcore.HotfixData;
import emu.lunarcore.HotfixData.HotfixEntry;
import emu.lunarcore.LunarCore;

/**
 * Automatically fetches and caches official hotfix CDN URLs per client version
 * (e.g. OSBETAWin4.7.54) from official dispatch/gateway endpoints so LunarCore
 * can serve full DesignData/Asb/Lua/Ifix updates standalone after hdiff updates.
 */
public final class HotfixAutoFetcher {
    private static final Pattern SAFE_VERSION = Pattern.compile("^[A-Za-z0-9._-]{3,64}$");
    private static final Pattern SAFE_SEED = Pattern.compile("^[A-Za-z0-9_-]{4,64}$");
    private static final Pattern SAFE_INT = Pattern.compile("^[0-9]{1,6}$");
    private static final long FAILURE_COOLDOWN_MS = 60_000L;

    private static final String OS_BETA_DISPATCH = "https://globaldp-beta-os01.starrails.com/query_dispatch";
    private static final String CN_BETA_DISPATCH = "https://globaldp-beta-cn01.bhsr.com/query_dispatch";
    private static final String OS_PROD_DISPATCH = "https://prod-global-dispatch.starrails.com/query_dispatch";
    private static final String CN_PROD_DISPATCH = "https://prod-gf-cn-dp01.bhsr.com/query_dispatch";

    private static final int GATE_RETCODE = 1;
    private static final int GATE_EX_RESOURCE_URL = 8;
    private static final int GATE_LUA_URL = 9;
    private static final int GATE_ASSET_BUNDLE_URL = 13;
    private static final int GATE_BASE_ASSET_BUNDLE_URL = 1507;
    private static final int GATE_IFIX_URL = 1895;

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    private static final Map<String, Long> RECENT_FAILURES = new ConcurrentHashMap<>();
    private static final Map<String, Object> VERSION_LOCKS = new ConcurrentHashMap<>();

    private HotfixAutoFetcher() {
    }

    public static HotfixData resolveForRequest(
            HotfixData configured,
            String version,
            String dispatchSeed,
            String languageType,
            String platformType,
            String channelId,
            String subChannelId,
            Runnable persistCallback) {
        if (configured == null) {
            return new HotfixData();
        }

        // 1. Version-specific cached entry takes priority so each client version receives its exact hotfix URLs.
        HotfixData versionCached = configured.getCachedForVersion(version);
        if (versionCached != null) {
            return versionCached;
        }

        // 2. Manual top-level hotfix.json override (backward compatible).
        if (configured.hasAnyUrl()) {
            return configured;
        }

        // 3. Auto-fetch from official dispatch/gateway when enabled and client passed version + dispatch_seed.
        if (!configured.autoFetch || !isValidVersion(version) || !isValidSeed(dispatchSeed)) {
            return configured;
        }

        String failKey = version + "|" + dispatchSeed;
        long now = System.currentTimeMillis();
        Long lastFailure = RECENT_FAILURES.get(failKey);
        if (lastFailure != null && (now - lastFailure) < FAILURE_COOLDOWN_MS) {
            return configured;
        }

        Object lock = VERSION_LOCKS.computeIfAbsent(version, k -> new Object());
        synchronized (lock) {
            versionCached = configured.getCachedForVersion(version);
            if (versionCached != null) {
                return versionCached;
            }
            lastFailure = RECENT_FAILURES.get(failKey);
            if (lastFailure != null && (System.currentTimeMillis() - lastFailure) < FAILURE_COOLDOWN_MS) {
                return configured;
            }

            HotfixEntry fetched = fetchFromOfficial(
                    version,
                    dispatchSeed,
                    sanitizeInt(languageType, "3"),
                    sanitizeInt(platformType, "3"),
                    sanitizeInt(channelId, "1"),
                    sanitizeInt(subChannelId, "1"));
            if (fetched != null && fetched.hasAnyUrl()) {
                RECENT_FAILURES.remove(failKey);
                configured.putVersion(version, fetched);
                if (persistCallback != null) {
                    persistCallback.run();
                }
                LunarCore.getLogger().info(
                        "Auto-fetched hotfix URLs for {} (design={}, lua={}, asb={})",
                        version,
                        !fetched.exResourceUrl.isBlank(),
                        !fetched.luaUrl.isBlank(),
                        !fetched.assetBundleUrl.isBlank());
                return fetched.toHotfixData();
            }

            RECENT_FAILURES.put(failKey, System.currentTimeMillis());
            return configured;
        }
    }

    public static HotfixEntry fetchFromOfficial(
            String version,
            String dispatchSeed,
            String languageType,
            String platformType,
            String channelId,
            String subChannelId) {
        String dispatchEndpoint = selectDispatchEndpoint(version);
        if (dispatchEndpoint == null) {
            LunarCore.getLogger().warn("Hotfix auto-fetch skipped: unsupported version prefix '{}'", version);
            return null;
        }

        try {
            long ts = System.currentTimeMillis() / 1000L;
            String dispatchUrl = dispatchEndpoint
                    + "?version=" + enc(version)
                    + "&t=" + ts
                    + "&language_type=" + enc(languageType)
                    + "&platform_type=" + enc(platformType)
                    + "&channel_id=" + enc(channelId)
                    + "&sub_channel_id=" + enc(subChannelId)
                    + "&is_new_format=1";

            byte[] dispatchRaw = fetchBase64Proto(dispatchUrl);
            if (dispatchRaw == null) {
                return null;
            }

            List<String> gatewayUrls = parseDispatchGatewayUrls(dispatchRaw);
            for (String gatewayUrl : gatewayUrls) {
                if (!isAllowedDispatchHost(gatewayUrl)) {
                    continue;
                }
                String sep = gatewayUrl.contains("?") ? "&" : "?";
                String fullGwUrl = gatewayUrl + sep
                        + "version=" + enc(version)
                        + "&t=" + ts
                        + "&language_type=" + enc(languageType)
                        + "&platform_type=" + enc(platformType)
                        + "&dispatch_seed=" + enc(dispatchSeed)
                        + "&channel_id=" + enc(channelId)
                        + "&sub_channel_id=" + enc(subChannelId)
                        + "&is_need_url=1&account_type=1";

                byte[] gwRaw = fetchBase64Proto(fullGwUrl);
                if (gwRaw == null) {
                    continue;
                }
                HotfixEntry entry = parseGatewayHotfix(gwRaw, version);
                if (entry != null && entry.hasAnyUrl()) {
                    return entry;
                }
            }
            LunarCore.getLogger().warn("Hotfix auto-fetch found no active gateway URLs for {}", version);
            return null;
        } catch (Exception e) {
            LunarCore.getLogger().warn("Hotfix auto-fetch failed for {}: {}", version, e.getMessage());
            return null;
        }
    }

    public static String selectDispatchEndpoint(String version) {
        if (!isValidVersion(version)) {
            return null;
        }
        String upper = version.toUpperCase(Locale.ROOT);
        if (upper.startsWith("OSBETA")) {
            return OS_BETA_DISPATCH;
        }
        if (upper.startsWith("CNBETA")) {
            return CN_BETA_DISPATCH;
        }
        if (upper.startsWith("OSPROD")) {
            return OS_PROD_DISPATCH;
        }
        if (upper.startsWith("CNPROD")) {
            return CN_PROD_DISPATCH;
        }
        return null;
    }

    public static boolean isAllowedDispatchHost(String url) {
        return hasAllowedHttpsHost(url, new String[]{".starrails.com", ".bhsr.com"});
    }

    public static boolean isAllowedHotfixCdnUrl(String url) {
        return hasAllowedHttpsHost(url, new String[]{".starrails.com", ".bhsr.com", ".hoyoverse.com", ".mihoyo.com"});
    }

    private static boolean hasAllowedHttpsHost(String url, String[] allowedSuffixes) {
        if (url == null || url.isBlank()) {
            return false;
        }
        try {
            URI uri = URI.create(url.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme())) {
                return false;
            }
            String host = uri.getHost();
            if (host == null || host.isBlank()) {
                return false;
            }
            String lower = host.toLowerCase(Locale.ROOT);
            for (String suffix : allowedSuffixes) {
                if (lower.endsWith(suffix)) {
                    return true;
                }
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    public static List<String> parseDispatchGatewayUrls(byte[] protoBytes) {
        List<String> urls = new ArrayList<>();
        if (protoBytes == null || protoBytes.length == 0) {
            return urls;
        }
        int[] pos = new int[]{0};
        while (pos[0] < protoBytes.length) {
            long tag = readVarint(protoBytes, pos);
            if (tag < 0) break;
            int field = (int) (tag >>> 3);
            int wire = (int) (tag & 7);
            if (field == 4 && wire == 2) {
                byte[] regionBytes = readBytes(protoBytes, pos);
                if (regionBytes == null) break;
                parseRegionEntryUrls(regionBytes, urls);
            } else if (!skipField(protoBytes, pos, wire)) {
                break;
            }
        }
        return urls;
    }

    private static void parseRegionEntryUrls(byte[] regionBytes, List<String> out) {
        int[] pos = new int[]{0};
        while (pos[0] < regionBytes.length) {
            long tag = readVarint(regionBytes, pos);
            if (tag < 0) break;
            int field = (int) (tag >>> 3);
            int wire = (int) (tag & 7);
            if ((field == 3 || field == 7) && wire == 2) {
                byte[] val = readBytes(regionBytes, pos);
                if (val == null) break;
                String candidate = new String(val, StandardCharsets.UTF_8).trim();
                if (isAllowedDispatchHost(candidate) && !out.contains(candidate)) {
                    out.add(candidate);
                }
            } else if (!skipField(regionBytes, pos, wire)) {
                break;
            }
        }
    }

    public static HotfixEntry parseGatewayHotfix(byte[] protoBytes) {
        return parseGatewayHotfix(protoBytes, null);
    }

    public static HotfixEntry parseGatewayHotfix(byte[] protoBytes, String version) {
        if (protoBytes == null || protoBytes.length == 0) {
            return null;
        }
        boolean v48 = GateServer4752.isVersion48(version);
        int fRetcode = v48 ? 7 : GATE_RETCODE;
        int fExRes = v48 ? 10 : GATE_EX_RESOURCE_URL;
        int fLua = v48 ? 8 : GATE_LUA_URL;
        int fAsb = v48 ? 1 : GATE_ASSET_BUNDLE_URL;
        int fBaseAsb = v48 ? 705 : GATE_BASE_ASSET_BUNDLE_URL;
        int fIfix = v48 ? 1641 : GATE_IFIX_URL;

        HotfixEntry entry = new HotfixEntry();
        long retcode = 0;
        int[] pos = new int[]{0};
        while (pos[0] < protoBytes.length) {
            long tag = readVarint(protoBytes, pos);
            if (tag < 0) break;
            int field = (int) (tag >>> 3);
            int wire = (int) (tag & 7);
            if (field == fRetcode && wire == 0) {
                long v = readVarint(protoBytes, pos);
                if (v < 0) break;
                retcode = v;
            } else if (wire == 2 && (field == fExRes
                    || field == fLua
                    || field == fAsb
                    || field == fBaseAsb
                    || field == fIfix)) {
                byte[] val = readBytes(protoBytes, pos);
                if (val == null) break;
                String url = new String(val, StandardCharsets.UTF_8).trim();
                if (!isAllowedHotfixCdnUrl(url)) {
                    continue;
                }
                if (field == fExRes) entry.exResourceUrl = url;
                else if (field == fLua) entry.luaUrl = url;
                else if (field == fAsb) entry.assetBundleUrl = url;
                else if (field == fBaseAsb) entry.baseAssetBundleUrl = url;
                else if (field == fIfix) entry.ifixUrl = url;
            } else if (!skipField(protoBytes, pos, wire)) {
                break;
            }
        }
        if (retcode != 0) {
            return null;
        }
        if (entry.baseAssetBundleUrl.isBlank() && !entry.assetBundleUrl.isBlank()) {
            entry.baseAssetBundleUrl = entry.assetBundleUrl;
        }
        if (entry.assetBundleUrl.isBlank() && !entry.baseAssetBundleUrl.isBlank()) {
            entry.assetBundleUrl = entry.baseAssetBundleUrl;
        }
        return entry.hasAnyUrl() ? entry : null;
    }

    private static byte[] fetchBase64Proto(String url) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(8))
                .header("User-Agent", "UnityPlayer/2019.4.34f1")
                .GET()
                .build();
        HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() != 200 || resp.body() == null || resp.body().isBlank()) {
            return null;
        }
        try {
            return Base64.getMimeDecoder().decode(resp.body().trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean isValidVersion(String version) {
        return version != null && SAFE_VERSION.matcher(version).matches();
    }

    private static boolean isValidSeed(String seed) {
        return seed != null && SAFE_SEED.matcher(seed).matches();
    }

    private static String sanitizeInt(String value, String fallback) {
        return (value != null && SAFE_INT.matcher(value).matches()) ? value : fallback;
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static long readVarint(byte[] buf, int[] pos) {
        long result = 0;
        int shift = 0;
        while (pos[0] < buf.length && shift < 64) {
            int b = buf[pos[0]++] & 0xFF;
            result |= (long) (b & 0x7F) << shift;
            if ((b & 0x80) == 0) {
                return result;
            }
            shift += 7;
        }
        return -1;
    }

    private static byte[] readBytes(byte[] buf, int[] pos) {
        long lenLong = readVarint(buf, pos);
        if (lenLong < 0 || lenLong > buf.length - pos[0]) {
            return null;
        }
        int len = (int) lenLong;
        byte[] out = new byte[len];
        System.arraycopy(buf, pos[0], out, 0, len);
        pos[0] += len;
        return out;
    }

    private static boolean skipField(byte[] buf, int[] pos, int wire) {
        return switch (wire) {
            case 0 -> readVarint(buf, pos) >= 0;
            case 1 -> {
                if (pos[0] + 8 > buf.length) yield false;
                pos[0] += 8;
                yield true;
            }
            case 2 -> {
                long len = readVarint(buf, pos);
                if (len < 0 || len > buf.length - pos[0]) yield false;
                pos[0] += (int) len;
                yield true;
            }
            case 5 -> {
                if (pos[0] + 4 > buf.length) yield false;
                pos[0] += 4;
                yield true;
            }
            default -> false;
        };
    }

    public static void clearFailureCooldownsForTest() {
        RECENT_FAILURES.clear();
    }
}
