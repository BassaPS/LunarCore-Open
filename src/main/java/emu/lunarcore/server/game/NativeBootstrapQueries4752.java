package emu.lunarcore.server.game;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.WeakHashMap;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import emu.lunarcore.LunarCore;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.SessionState;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/** Explicit native replies for observed 4.7.52 initialization requests.
 *
 * Existing handlers always take precedence. The catalog contains reviewed
 * request/response pairs and native bytes; it is not an opcode-name heuristic.
 * Empty module queries represent absent local data, without unlocking content,
 * granting rewards or writing player progress.
 */
public final class NativeBootstrapQueries4752 {
    private static final Int2ObjectMap<Reply> QUERIES = new Int2ObjectOpenHashMap<>();
    private static final IntSet RESPONSES = new IntOpenHashSet();
    private static final IntSet NOTIFICATIONS = new IntOpenHashSet();
    // Legacy LunarCore has no persistent tracking ledger. This retains only
    // the current session's UI selection, never mission completion/progress.
    private static final Map<GameSession, Integer> TRACKING = new WeakHashMap<>();

    static {
        try (InputStream stream = NativeBootstrapQueries4752.class.getResourceAsStream(
                "/protocol/bootstrap-4752.json")) {
            if (stream == null) throw new IllegalStateException("Missing 4.7.52 bootstrap catalog");
            JsonObject catalog = JsonParser.parseReader(new InputStreamReader(stream,
                    StandardCharsets.UTF_8)).getAsJsonObject();
            String gameVersion = catalog.get("game_version").getAsString();
            if (!"OSBETAWin4.8.51".equals(gameVersion) && !"OSBETAWin4.7.52".equals(gameVersion)) {
                throw new IllegalStateException("Wrong bootstrap protocol version: " + gameVersion);
            }
            JsonArray entries = catalog.getAsJsonArray("queries");
            if (entries.size() > 1024) throw new IllegalStateException("Bootstrap catalog too large");
            for (var value : entries) {
                JsonObject entry = value.getAsJsonObject();
                int request = command(entry.get("request_id").getAsInt());
                int response = command(entry.get("response_id").getAsInt());
                String mode = entry.get("mode").getAsString();
                if (!mode.equals("readonly") && !mode.equals("tracking")
                        && !mode.equals("unsupported")) {
                    throw new IllegalStateException("Unreviewed bootstrap mode: " + mode);
                }
                byte[] body = Base64.getDecoder().decode(entry.get("payload_base64").getAsString());
                if (body.length > 65536 || QUERIES.containsKey(request)) {
                    throw new IllegalStateException("Invalid bootstrap entry: " + request);
                }
                QUERIES.put(request, new Reply(response, body, mode));
                RESPONSES.add(response);
            }
            for (var value : catalog.getAsJsonArray("ignored_notifications")) {
                int notification = command(value.getAsInt());
                if (QUERIES.containsKey(notification)) {
                    throw new IllegalStateException("Notification is also a request: " + notification);
                }
                NOTIFICATIONS.add(notification);
            }
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException("Invalid 4.7.52 bootstrap catalog", e);
        }
    }

    private NativeBootstrapQueries4752() {
    }

    private static int command(int id) {
        if (id < 1 || id > 65535) throw new IllegalArgumentException("Invalid command ID");
        return id;
    }

    public static boolean isResponse(int command) {
        return RESPONSES.contains(command);
    }

    public static boolean tryHandle(GameSession session, int command, byte[] request) {
        if (session.getState() != SessionState.ACTIVE) return false;
        if (NOTIFICATIONS.contains(command)) return true;
        Reply reply = QUERIES.get(command);
        if (reply == null) return false;
        BasePacket packet = new BasePacket(reply.response);
        byte[] body = reply.mode.equals("tracking") ? updateTracking(session, request) : reply.body;
        packet.setData(body);
        session.send(packet);
        LunarCore.getLogger().debug("Bootstrap reply request={} response={} mode={} bytes={}",
                command, reply.response, reply.mode, body.length);
        return true;
    }

    private static byte[] updateTracking(GameSession session, byte[] request) {
        int selected = 0;
        int alternate = 0;
        int result = 0;
        try {
            ProtoSource input = ProtoSource.newInstance(request);
            for (int tag; (tag = input.readTag()) != 0;) {
                if (tag == 8) selected = input.readUInt32();
                else if (tag == 24) alternate = input.readUInt32();
                else if (!input.skipField(tag)) throw new IOException("Unexpected tracking field");
            }
            selected = Integer.compareUnsigned(selected, 1) > 0 ? selected : alternate;
            // Auto-selection has no running mission in the legacy state model.
            if (Integer.compareUnsigned(selected, 1) <= 0) selected = 0;
        } catch (IOException | RuntimeException e) {
            result = 1;
        }
        int previous;
        synchronized (TRACKING) {
            previous = TRACKING.getOrDefault(session, 0);
            if (result == 0) TRACKING.put(session, selected);
            else selected = previous;
        }
        int size = ProtoSink.computeUInt32Size(3, selected)
                + ProtoSink.computeUInt32Size(6, result)
                + ProtoSink.computeUInt32Size(14, previous);
        byte[] bytes = new byte[size];
        ProtoSink output = ProtoSink.newInstance(bytes, 0, bytes.length);
        try {
            output.writeUInt32(3, selected);
            output.writeUInt32(6, result);
            output.writeUInt32(14, previous);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode mission tracking reply", e);
        }
        output.checkNoSpaceLeft();
        return bytes;
    }

    private static final class Reply {
        private final int response;
        private final byte[] body;
        private final String mode;

        private Reply(int response, byte[] body, String mode) {
            this.response = response;
            this.body = body;
            this.mode = mode;
        }
    }
}
