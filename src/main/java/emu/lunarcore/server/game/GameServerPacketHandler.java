package emu.lunarcore.server.game;

import java.util.Set;

import org.reflections.Reflections;

import emu.lunarcore.LunarCore;
import emu.lunarcore.server.packet.*;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;

@SuppressWarnings("unchecked")
public class GameServerPacketHandler {
    private final Int2ObjectMap<PacketHandler> handlers;

    public GameServerPacketHandler() {
        this.handlers = new Int2ObjectOpenHashMap<>();

        this.registerHandlers();
    }

    public void registerPacketHandler(Class<? extends PacketHandler> handlerClass) {
        try {
            Opcodes opcode = handlerClass.getAnnotation(Opcodes.class);

            if (opcode == null || opcode.disabled() || opcode.value() <= 0) {
                return;
            }
            
            this.handlers.put(opcode.value(), handlerClass.getDeclaredConstructor().newInstance());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void registerHandlers() {
        Reflections reflections = LunarCore.getStartupReflections();
        Set<?> handlerClasses = reflections.getSubTypesOf(PacketHandler.class);

        for (Object obj : handlerClasses) {
            this.registerPacketHandler((Class<? extends PacketHandler>) obj);
        }

        LunarCore.getLogger().info("Game Server registered " + this.handlers.size() + " packet handlers");
    }

    public void handle(GameSession session, int cmdId, byte[] data) {
        PacketHandler handler = this.handlers.get(cmdId);

        if (cmdId != CmdId.PlayerHeartBeatCsReq && LunarCore.getLogger().isDebugEnabled()
                && !(LunarCore.getConfig().getLogOptions().filterLoopingPackets
                        && CmdIdUtils.IGNORED_LOG_PACKETS.contains(cmdId))) {
            LunarCore.getLogger().debug("Game request cmd={} name={} state={} bytes={} handler={}",
                    cmdId, CmdIdUtils.getCmdIdName(cmdId), session.getState(), data == null ? -1 : data.length,
                    handler == null ? "missing" : handler.getClass().getSimpleName());
        }

        if (handler != null) {
            try {
                // Make sure session is ready for packets
                SessionState state = session.getState();

                if (cmdId == CmdId.PlayerHeartBeatCsReq) {
                    // Always continue if packet is ping request
                } else if (cmdId == CmdId.PlayerGetTokenCsReq) {
                    if (state != SessionState.WAITING_FOR_TOKEN) {
                        return;
                    }
                } else if (cmdId == CmdId.PlayerLoginCsReq) {
                    if (state != SessionState.WAITING_FOR_LOGIN) {
                        return;
                    }
                } else {
                    if (state != SessionState.ACTIVE) {
                        return;
                    }
                }
                
                // Handle packet
                handler.handle(session, data);
            } catch (Throwable ex) {
                LunarCore.getLogger().error("Error handling packet cmd={} ({})", cmdId, CmdIdUtils.getCmdIdName(cmdId), ex);
            }
        }

        if (handler == null) {
            if (NativeRogueUnavailable4752.tryHandleMissing(session, cmdId)) return;
            try {
                // Explicit tutorial compatibility dispatch also works on a live
                // server without mutating its handler registry from another thread.
                if (NativeTutorial4752.tryHandleMissing(session, cmdId, data)) return;
            } catch (Exception ex) {
                ex.printStackTrace();
                return;
            }
            if (NativeBootstrapQueries4752.tryHandle(session, cmdId, data)) return;
            // Metadata only: diagnosing a new client command does not require
            // logging authentication data or other packet contents.
            LunarCore.getLogger().debug("No handler for command {} ({}) in state {}",
                    cmdId, CmdIdUtils.getCmdIdName(cmdId), session.getState());
        }
    }
}
