package emu.lunarcore.server.http.handlers;

import org.jetbrains.annotations.NotNull;

import emu.lunarcore.HotfixData;
import emu.lunarcore.LunarCore;
import emu.lunarcore.server.http.GateServer4752;
import emu.lunarcore.server.http.HotfixAutoFetcher;
import emu.lunarcore.server.game.crypto.RuntimeTransportKeys;
import emu.lunarcore.util.Utils;
import io.javalin.http.Context;
import io.javalin.http.Handler;

public class QueryGatewayHandler implements Handler {

    public QueryGatewayHandler() {

    }

    @Override
    public void handle(@NotNull Context ctx) throws Exception {
        var server = LunarCore.getConfig().getGameServer();
        String version = ctx.queryParam("version");
        String dispatchSeed = ctx.queryParam("dispatch_seed");
        HotfixData resolvedHotfix = HotfixAutoFetcher.resolveForRequest(
                LunarCore.getHotfixData(),
                version,
                dispatchSeed,
                ctx.queryParam("language_type"),
                ctx.queryParam("platform_type"),
                ctx.queryParam("channel_id"),
                ctx.queryParam("sub_channel_id"),
                LunarCore::saveHotfixData);

        byte[] gateserver = GateServer4752.encodeForVersion(version, server.getId(), server.getPublicAddress(),
                server.getPublicPort(), resolvedHotfix, RuntimeTransportKeys.gateway());

        // Log
        if (LunarCore.getConfig().getLogOptions().connections) {
            LunarCore.getLogger().info("Client request: query_gateway (version={})", version == null ? "" : version);
        }

        // Encode to base64 and send to client
        ctx.result(Utils.base64Encode(gateserver));
    }

}
