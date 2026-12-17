package emu.lunarcore.server.game;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.reflections.Reflections;

import emu.lunarcore.LunarCore;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CacheablePacket;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class GameServerPacketCache {
    private final Map<Integer, ByteBuf> packets;
    
    public GameServerPacketCache() {
        // Sessions and the game timer may populate this cache concurrently.
        this.packets = new ConcurrentHashMap<>();
        
        // Pre cache packets
        var list = new Reflections(LunarCore.class.getPackageName()).getTypesAnnotatedWith(CacheablePacket.class);
        for (Class<?> packetClass : list) {
            try {
                if (BasePacket.class.isAssignableFrom(packetClass)) {
                    var packet = (BasePacket) packetClass.getDeclaredConstructor().newInstance();
                    this.packets.put(packet.getCmdId(), Unpooled.wrappedBuffer(packet.build()));
                }
            } catch (Exception e) {
                // Ignored
            }
        }
    }
    
    public ByteBuf getCachedPacket(int cmdId) {
        return this.packets.computeIfAbsent(cmdId, id -> Unpooled.wrappedBuffer(new BasePacket(id).build()));
    }
}
