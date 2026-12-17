package emu.lunarcore;

import java.util.LinkedHashMap;
import java.util.Map;

public class HotfixData {
    public String assetBundleUrl = "";
    public String baseAssetBundleUrl = "";
    public String exResourceUrl = "";
    public String luaUrl = "";
    public String ifixUrl = "";

    public boolean autoFetch = true;
    public Map<String, HotfixEntry> versions = new LinkedHashMap<>();

    private int customMdkResVersion = 0;
    private int customIfixVersion = 0;

    public static class HotfixEntry {
        public String assetBundleUrl = "";
        public String baseAssetBundleUrl = "";
        public String exResourceUrl = "";
        public String luaUrl = "";
        public String ifixUrl = "";

        public boolean hasAnyUrl() {
            return isNonBlank(assetBundleUrl)
                    || isNonBlank(baseAssetBundleUrl)
                    || isNonBlank(exResourceUrl)
                    || isNonBlank(luaUrl)
                    || isNonBlank(ifixUrl);
        }

        public HotfixData toHotfixData() {
            HotfixData data = new HotfixData();
            data.assetBundleUrl = nonNull(assetBundleUrl);
            data.baseAssetBundleUrl = nonNull(baseAssetBundleUrl);
            data.exResourceUrl = nonNull(exResourceUrl);
            data.luaUrl = nonNull(luaUrl);
            data.ifixUrl = nonNull(ifixUrl);
            data.autoFetch = false;
            data.versions = null;
            return data;
        }

        public static HotfixEntry fromHotfixData(HotfixData data) {
            HotfixEntry entry = new HotfixEntry();
            if (data != null) {
                entry.assetBundleUrl = nonNull(data.assetBundleUrl);
                entry.baseAssetBundleUrl = nonNull(data.baseAssetBundleUrl);
                entry.exResourceUrl = nonNull(data.exResourceUrl);
                entry.luaUrl = nonNull(data.luaUrl);
                entry.ifixUrl = nonNull(data.ifixUrl);
            }
            return entry;
        }
    }

    public boolean hasAnyUrl() {
        return isNonBlank(assetBundleUrl)
                || isNonBlank(baseAssetBundleUrl)
                || isNonBlank(exResourceUrl)
                || isNonBlank(luaUrl)
                || isNonBlank(ifixUrl);
    }

    public synchronized void ensureInitialized() {
        if (this.versions == null) {
            this.versions = new LinkedHashMap<>();
        }
        this.assetBundleUrl = nonNull(this.assetBundleUrl);
        this.baseAssetBundleUrl = nonNull(this.baseAssetBundleUrl);
        this.exResourceUrl = nonNull(this.exResourceUrl);
        this.luaUrl = nonNull(this.luaUrl);
        this.ifixUrl = nonNull(this.ifixUrl);
    }

    public synchronized HotfixData getCachedForVersion(String version) {
        if (version != null && !version.isBlank() && this.versions != null) {
            HotfixEntry entry = this.versions.get(version);
            if (entry != null && entry.hasAnyUrl()) {
                return entry.toHotfixData();
            }
        }
        return null;
    }

    public synchronized void putVersion(String version, HotfixEntry entry) {
        if (version == null || version.isBlank() || entry == null || !entry.hasAnyUrl()) {
            return;
        }
        ensureInitialized();
        this.versions.put(version, entry);
    }

    public String getMdkResVersion() {
        if (this.customMdkResVersion != 0) {
            return Integer.toString(this.customMdkResVersion);
        } else if (this.luaUrl != null && !this.luaUrl.isBlank()) {
            return this.luaUrl.split("/")[this.luaUrl.split("/").length - 1].split("_")[1];
        }

        return null;
    }

    public String getIfixVersion() {
        if (this.customIfixVersion != 0) {
            return Integer.toString(this.customIfixVersion);
        } else if (this.ifixUrl != null && !this.ifixUrl.isBlank()) {
            return this.ifixUrl.split("/")[this.ifixUrl.split("/").length - 1].split("_")[1];
        }

        return null;
    }

    private static boolean isNonBlank(String value) {
        return value != null && !value.isBlank();
    }

    private static String nonNull(String value) {
        return value == null ? "" : value;
    }
}
