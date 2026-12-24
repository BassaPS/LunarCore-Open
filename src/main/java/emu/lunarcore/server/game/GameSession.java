package emu.lunarcore.server.game;

import java.net.InetSocketAddress;

import emu.lunarcore.LunarCore;
import emu.lunarcore.game.account.Account;
import emu.lunarcore.game.challenge.horiz.ChallengeHorizOpcodes;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.CmdIdUtils;
import emu.lunarcore.server.packet.SessionState;
import emu.lunarcore.util.Utils;
import emu.lunarcore.server.game.crypto.RuntimeTransportKeys;
import emu.lunarcore.server.game.crypto.SessionCipher;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.Int2LongMap;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import kcp.highway.Ukcp;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import us.hebi.quickbuf.ProtoMessage;

@Getter
public class GameSession {
    private final GameServer server;
    private final Int2LongMap packetCooldown;
    private InetSocketAddress address;

    private Account account;
    private Player player;

    @Setter private boolean sendHello = false;

    // Network
    @Getter(AccessLevel.PRIVATE) private Ukcp ukcp;
    @Getter(AccessLevel.NONE) private final ThreadLocal<Integer> requestPacketId = new ThreadLocal<>();
    // Packet IDs are scoped to a connection; persisted claims must not collide after reconnect.
    private final String requestIdentity = java.util.UUID.randomUUID().toString();
    @Getter(AccessLevel.NONE) private final SessionCipher cipher;
    
    // Flags
    private SessionState state = SessionState.WAITING_FOR_TOKEN;

    private GameSession(GameServer server) {
        this.server = server;
        this.packetCooldown = new Int2LongOpenHashMap();
        this.cipher = RuntimeTransportKeys.newSessionCipher();
    }

    public GameSession(GameServer server, Ukcp ukcp) {
        this(server);
        this.ukcp = ukcp;
        this.address = this.ukcp.user().getRemoteAddress();
    }

    public int getUid() {
        return this.player.getUid();
    }

    public boolean useSecretKey() {
        return this.cipher.isSessionKeyActive();
    }

    public boolean isUseSecretKey() {
        return this.useSecretKey();
    }

    public long getSecretKeySeed() {
        return this.cipher.sessionSeed();
    }

    public void setAccount(Account account) {
        this.account = account;
    }

    public void setPlayer(Player player) {
        this.player = player;
        this.player.setSession(this);
        this.getServer().registerPlayer(player);
    }

    public void setUseSecretKey(boolean key) {
        if (key && !this.cipher.isSessionKeyActive()) {
            this.cipher.completeTokenExchange(() -> {});
        } else if (!key && this.cipher.isSessionKeyActive()) {
            throw new IllegalStateException("An established session key cannot return to the gateway key");
        }
    }

    /** Queue the token reply under the gateway key before enabling the per-session key. */
    public void completeTokenExchange(BasePacket response) {
        if (this.ukcp == null || this.state != SessionState.WAITING_FOR_TOKEN
                || response.getCmdId() != CmdId.PlayerGetTokenScRsp) {
            throw new IllegalStateException("Token key transition requires a connected token response");
        }
        this.cipher.completeTokenExchange(() -> this.send(response));
    }

    public void setState(SessionState state) {
        this.state = state;
    }

    public void onConnect() {
        if (LunarCore.getConfig().getLogOptions().connections) {
            LunarCore.getLogger().info("Client connected from " + address.getHostString());
        }
    }

    public void onDisconnect() {
        if (LunarCore.getConfig().getLogOptions().connections) {
            LunarCore.getLogger().info("Client disconnected from " + address.getHostString());
        }

        this.state = SessionState.INACTIVE;

        if (player != null) {
            // Handle player logout event
            player.onLogout();
            
            // Save first
            player.save();
            
            // Deregister player from server
            this.getServer().deregisterPlayer(player);
        }
    }

    public void onMessage(ByteBuf packet) {
        ByteBuf decrypted = null;
        try {
            // KCP may supply a direct or shared buffer. Copy once and decrypt
            // the complete message, restarting XOR only at the message boundary.
            byte[] message = new byte[packet.readableBytes()];
            packet.getBytes(packet.readerIndex(), message);
            this.cipher.decryptOwnedMessage(message);
            decrypted = Unpooled.wrappedBuffer(message);

            // Decode each complete frame before allocating its payload.
            while (decrypted.readableBytes() > 0) {
                GameFrameCodec.Frame frame = GameFrameCodec.read(decrypted);
                int opcode = frame.command();
                int packetId = PacketHead4752.readPacketId(frame.header());
                byte[] data = new byte[frame.body().readableBytes()];
                frame.body().getBytes(frame.body().readerIndex(), data);

                // Log packet
                if (LunarCore.getConfig().getLogOptions().packets) {
                    if (!(LunarCore.getConfig().getLogOptions().filterLoopingPackets && CmdIdUtils.IGNORED_LOG_PACKETS.contains(opcode))) {
                        logPacket("RECV", opcode, data);
                    }
                }

                // Handle
                dispatchWithRequestId(packetId, () -> getServer().getPacketHandler().handle(this, opcode, data));
            }
        } catch (GameFrameCodec.FrameException e) {
            LunarCore.getLogger().debug("Rejected game frame: reason={} offset={} remaining={}",
                    e.reason(), e.offset(), e.remaining());
        } catch (PacketHead4752.HeaderException e) {
            LunarCore.getLogger().debug("Rejected game packet head: reason={}", e.reason());
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            if (decrypted != null) decrypted.release();
        }
    }

    public void send(BasePacket packet) {
        // Test
        if (packet.getCmdId() <= 0) {
            if (LunarCore.getConfig().getLogOptions().packets) {
                LunarCore.getLogger().warn("Tried to send packet with missing cmd id!");
            }
            return;
        }

        // Send
        this.send(buildPacket(packet));

        // Log
        if (LunarCore.getConfig().getLogOptions().packets) {
            if (!(LunarCore.getConfig().getLogOptions().filterLoopingPackets && CmdIdUtils.IGNORED_LOG_PACKETS.contains(packet.getCmdId()))) {
                logPacket("SEND", packet.getCmdId(), packet.getData());
            }
        }
    }
    
    /**
     * Sends a cached packet with the specified cmd id. If the packet isnt cacheable, then an empty packet is sent.
     * @param cmdId
     */
    public void send(int cmdId) {
        // Test
        if (cmdId <= 0) {
            if (LunarCore.getConfig().getLogOptions().packets) {
                LunarCore.getLogger().warn("Tried to send packet with missing cmd id!");
            }
            return;
        }
        
        // Get packet from the server's packet cache. This will allow us to reuse empty packets if needed.
        if (this.ukcp != null) {
            ByteBuf cached = getServer().getPacketCache().getCachedPacket(cmdId);
            byte[] header = responseHeader(cmdId);
            // Every session gets its own encrypted bytes, including empty and
            // notification packets. Never XOR the shared plaintext cache.
            this.send(GameFrameCodec.replaceHeader(cached, header));
        }
        
        // Log
        if (LunarCore.getConfig().getLogOptions().packets) {
            if (!(LunarCore.getConfig().getLogOptions().filterLoopingPackets && CmdIdUtils.IGNORED_LOG_PACKETS.contains(cmdId))) {
                logPacket("SEND", cmdId, Utils.EMPTY_BYTE_ARRAY);
            }
        }
    }

    public void send(byte[] bytes) {
        if (this.ukcp != null) {
            // A repeatable startup stall needs response correlation as well as
            // incoming command names. Trace selected initialization replies only;
            // never write authentication bodies, keys, or raw player payloads.
            if (this.state == SessionState.ACTIVE && LunarCore.getLogger().isDebugEnabled()
                    && bytes.length >= GameFrameCodec.FIXED_SIZE) {
                int command = ((bytes[4] & 255) << 8) | (bytes[5] & 255);
                if (command == CmdId.GetCurSceneInfoScRsp || command == CmdId.PlayerLoginFinishScRsp
                        || command == CmdId.GetAllLineupDataScRsp || command == CmdId.GetCurLineupDataScRsp
                        || command == CmdId.GetAvatarDataScRsp || command == CmdId.GetMissionStatusScRsp
                        || command == CmdId.GetMainMissionCustomValueScRsp || command == CmdId.GetArchiveDataScRsp
                        || command == CmdId.GetTutorialScRsp || command == CmdId.GetTutorialGuideScRsp) {
                    ByteBuf trace = Unpooled.wrappedBuffer(bytes);
                    try {
                        var frame = GameFrameCodec.read(trace);
                        var digest = java.security.MessageDigest.getInstance("SHA-256");
                        digest.update(frame.body().nioBuffer());
                        LunarCore.getLogger().debug(
                                "Login response session={} uid={} cmd={} rpc={} request_rpc={} bytes={} sha256={}",
                                Integer.toHexString(System.identityHashCode(this)), this.player == null ? 0 : this.player.getUid(),
                                command, Integer.toUnsignedString(PacketHead4752.readPacketId(frame.header())),
                                Integer.toUnsignedString(this.requestPacketId.get() == null ? 0 : this.requestPacketId.get()),
                                frame.body().readableBytes(), java.util.HexFormat.of().formatHex(digest.digest()));
                    } catch (Exception failure) {
                        // Diagnostics must not prevent an otherwise valid packet from being sent.
                        LunarCore.getLogger().debug("Login response trace failed: cmd={} error={}",
                                command, failure.getClass().getSimpleName());
                    } finally {
                        trace.release();
                    }
                }
            }
            ByteBuf buf = Unpooled.wrappedBuffer(this.cipher.encryptCopy(bytes));
            this.ukcp.write(buf);
            buf.release();
        }
    }

    /** Current request scope only; preserves all uint32 bits and returns zero outside a request. */
    public int getRequestPacketId() {
        Integer current = this.requestPacketId.get();
        return current == null ? 0 : current;
    }

    // Synchronous request scope: nested dispatch restores its caller, while
    // asynchronous sends on another thread never inherit this request's id.
    void dispatchWithRequestId(int packetId, Runnable handler) {
        Integer previous = this.requestPacketId.get();
        this.requestPacketId.set(packetId);
        try {
            handler.run();
        } finally {
            if (previous == null) this.requestPacketId.remove();
            else this.requestPacketId.set(previous);
        }
    }

    byte[] responseHeader(int cmdId) {
        Integer packetId = this.requestPacketId.get();
        if (NativeRogueModeCommands4752.isKnown(cmdId)) {
            return PacketHead4752.encode(NativeRogueModeCommands4752.isResponse(cmdId)
                    && packetId != null ? packetId : 0);
        }
        if (ChallengeHorizOpcodes.isResponse(cmdId)) {
            return PacketHead4752.encode(packetId == null ? 0 : packetId);
        }
        // New native reply IDs may have no name in the retained legacy catalog.
        // Only explicitly reviewed responses inherit the current request ID.
        if (NativeBootstrapQueries4752.isResponse(cmdId)) {
            return PacketHead4752.encode(packetId == null ? 0 : packetId);
        }
        return PacketHead4752.responseHeader(CmdIdUtils.getCmdIdName(cmdId), packetId == null ? 0 : packetId);
    }

    byte[] buildPacket(BasePacket packet) {
        return packet.build(responseHeader(packet.getCmdId()));
    }
    
    public void logPacket(String sendOrRecv, int opcode, ProtoMessage<?> payload) {
        logPacket(sendOrRecv, opcode, payload != null ? payload.toByteArray() : Utils.EMPTY_BYTE_ARRAY);
    }

    public void logPacket(String sendOrRecv, int opcode, byte[] payload) {
        LunarCore.getLogger().info(sendOrRecv + ": " + CmdIdUtils.getCmdIdName(opcode) + " (" + opcode + ")" + System.lineSeparator() + Utils.bytesToHex(payload));
    }

    public void close() {
        if (this.ukcp != null) {
            this.ukcp.close();
        }
    }
}
