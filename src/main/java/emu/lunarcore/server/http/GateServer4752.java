package emu.lunarcore.server.http;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Base64;

import emu.lunarcore.HotfixData;
import emu.lunarcore.server.game.crypto.Ec2b;
import us.hebi.quickbuf.ProtoSink;

/**
 * HTTP gateway wire format for OSBETAWin4.7.52. This intentionally does not use
 * the retained 4.2 Gateserver class, whose field numbers have different meanings.
 *
 * Fields are bound to GateServer in the native descriptor SHA-256 below. The
 * five existing HotfixData URL names remain the public configuration contract.
 * Obsolete unknown flags and MdkResVersion/IfixVersion are not transmitted.
 * The production overload includes the EC2B material shared with game sessions.
 * The four-argument overload is useful for key-independent format verification.
 */
public final class GateServer4752 {
    public static final String GAME_VERSION = "OSBETAWin4.7.52";
    public static final String DESCRIPTOR_SHA256 =
            "706226cbfc71d8b871576223972d8447c37d32483a517f0e9d51ca84e397ecf3";

    private static final int PORT = 5;
    private static final int ENABLE_VIDEO_BUNDLE_VERSION_UPDATE = 6;
    private static final int DESIGN_DATA_BUNDLE_URL = 8;
    private static final int LUA_BUNDLE_URL = 9;
    private static final int REGION_NAME = 10;
    private static final int VIDEO_BUNDLE_URL = 13;
    private static final int ENABLE_DESIGN_DATA_BUNDLE_VERSION_UPDATE = 14;
    private static final int IP = 15;
    private static final int USE_TCP = 455;
    private static final int CLIENT_SECRET_KEY = 555;
    private static final int BASE_ASSET_BUNDLE_URL = 1507;
    private static final int IFIX_PATCH_URL = 1895;

    private GateServer4752() {
    }

    /** Encodes configured values without starting LunarCore, opening a DB or resolving URLs. */
    public static byte[] encode(String regionName, String ip, int port, HotfixData hotfix) throws IOException {
        return encodeValues(regionName, ip, port, hotfix, null);
    }

    public static byte[] encode(String regionName, String ip, int port, HotfixData hotfix, Ec2b gatewayKey) throws IOException {
        if (gatewayKey == null) throw new IllegalArgumentException("Gateway EC2B must not be null");
        return encodeValues(regionName, ip, port, hotfix, Base64.getEncoder().encodeToString(gatewayKey.encode()));
    }

    private static byte[] encodeValues(String regionName, String ip, int port, HotfixData hotfix, String clientKey) throws IOException {
        if (regionName == null || regionName.isBlank() || ip == null || ip.isBlank()) {
            throw new IllegalArgumentException("Gateway region name and public address must be nonblank");
        }
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Gateway public port must be between 1 and 65535");
        }
        if (hotfix == null) {
            throw new IllegalArgumentException("Gateway HotfixData must not be null");
        }

        // Stable field order makes emitted bytes deterministic. Null/blank
        // optional URLs are omitted, preserving the old configuration behavior.
        List<StringField> strings = List.of(
                stringField(DESIGN_DATA_BUNDLE_URL, hotfix.exResourceUrl),
                stringField(LUA_BUNDLE_URL, hotfix.luaUrl),
                stringField(REGION_NAME, regionName),
                stringField(VIDEO_BUNDLE_URL, hotfix.assetBundleUrl),
                stringField(IP, ip),
                stringField(CLIENT_SECRET_KEY, clientKey),
                stringField(BASE_ASSET_BUNDLE_URL, hotfix.baseAssetBundleUrl),
                stringField(IFIX_PATCH_URL, hotfix.ifixUrl));

        int size = scalarSize(PORT, port)
                + scalarSize(ENABLE_VIDEO_BUNDLE_VERSION_UPDATE, 1)
                + scalarSize(ENABLE_DESIGN_DATA_BUNDLE_VERSION_UPDATE, 1)
                + scalarSize(USE_TCP, 0);
        for (StringField field : strings) {
            if (field.utf8().length == 0) continue;
            size = Math.addExact(size, ProtoSink.computeUInt32SizeNoTag((field.number() << 3) | 2)
                    + ProtoSink.computeUInt32SizeNoTag(field.utf8().length) + field.utf8().length);
        }

        byte[] bytes = new byte[size];
        ProtoSink output = ProtoSink.newInstance(bytes, 0, bytes.length);
        writeScalar(output, PORT, port);
        writeScalar(output, ENABLE_VIDEO_BUNDLE_VERSION_UPDATE, 1);
        writeScalar(output, ENABLE_DESIGN_DATA_BUNDLE_VERSION_UPDATE, 1);
        writeScalar(output, USE_TCP, 0); // LunarCore's existing transport is KCP.
        for (StringField field : strings) {
            writeString(output, field);
        }
        return bytes;
    }

    private static int scalarSize(int field, int value) {
        return ProtoSink.computeUInt32SizeNoTag(field << 3) + ProtoSink.computeUInt32SizeNoTag(value);
    }

    private static void writeScalar(ProtoSink output, int field, int value) throws IOException {
        output.writeUInt32NoTag(field << 3);
        output.writeUInt32NoTag(value);
    }

    private static StringField stringField(int field, String value) {
        return new StringField(field, value == null || value.isBlank()
                ? new byte[0] : value.getBytes(StandardCharsets.UTF_8));
    }

    private static void writeString(ProtoSink output, StringField field) throws IOException {
        if (field.utf8().length == 0) return;
        output.writeUInt32NoTag((field.number() << 3) | 2);
        output.writeUInt32NoTag(field.utf8().length);
        output.writeRawBytes(field.utf8());
    }

    private record StringField(int number, byte[] utf8) {
    }
}
