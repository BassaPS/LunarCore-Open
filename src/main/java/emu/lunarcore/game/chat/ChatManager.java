package emu.lunarcore.game.chat;

import java.util.Collection;

import emu.lunarcore.GameConstants;
import emu.lunarcore.LunarCore;
import emu.lunarcore.game.player.BasePlayerManager;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.packet.send.PacketRevcMsgScNotify;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectList;
import lombok.AccessLevel;
import lombok.Getter;

public class ChatManager extends BasePlayerManager {
    @Getter(AccessLevel.PRIVATE)
    private final Int2ObjectMap<ObjectList<ChatMessage>> history;

    public ChatManager(Player player) {
        super(player);
        this.history = new Int2ObjectOpenHashMap<>();
    }
    
    public Collection<ChatMessage> getHistoryByUid(int uid) {
        return getHistory().get(uid);
    }
    
    public void addChatMessage(ChatMessage message) {
        // Conversation partner UID (always the other side, e.g. 99 for basaps bot)
        int targetPlayerUid = this.getPlayer().getUid() == message.getToUid() ? message.getFromUid() : message.getToUid();
        // Add to chat history
        if (GameConstants.MAX_CHAT_HISTORY > 0) {
            // Add to history list
            var list = getHistory().computeIfAbsent(targetPlayerUid, x -> new ObjectArrayList<>());
            list.add(message);
            // Check max size
            while (list.size() >= GameConstants.MAX_CHAT_HISTORY) {
                list.remove(0);
            }
        }
        // Send to client with source_uid = conversation partner UID (4.7.52 RevcMsgScNotify)
        getPlayer().sendPacket(new PacketRevcMsgScNotify(targetPlayerUid, message));
    }

    public void sendChat(int targetUid, String text) {
        // Sanity checks
        if (text == null || text.isBlank()) {
            return;
        }
        String trimmed = text.trim();

        // Direct chat with basaps command bot (UID 99)
        if (targetUid == GameConstants.SERVER_CONSOLE_UID) {
            // Silent internal telemetry commands (no chat echo bubble)
            if (trimmed.startsWith("/dps _live ") || trimmed.startsWith("/dps _sync ")) {
                LunarCore.getCommandManager().invoke(getPlayer(), trimmed);
                return;
            }
            // Echo player's own message into chat history & UI first (redact password commands)
            String displayText = emu.lunarcore.command.CommandManager.redactSensitiveCommand(trimmed);
            this.addChatMessage(new ChatMessage(this.getPlayer().getUid(), targetUid, displayText));
            if (trimmed.charAt(0) == '!' || trimmed.charAt(0) == '/') {
                LunarCore.getCommandManager().invoke(getPlayer(), trimmed);
                return;
            }
            // Allow convenient direct keywords without leading slash in basaps chat
            String firstToken = trimmed.split("\\s+")[0].toLowerCase();
            if (firstToken.equals("ヘルプ") || firstToken.equals("コマンド")) {
                LunarCore.getCommandManager().invoke(getPlayer(), "/help");
                return;
            }
            if (LunarCore.getCommandManager().getCommands().containsKey(firstToken)) {
                LunarCore.getCommandManager().invoke(getPlayer(), "/" + trimmed);
                return;
            }
            getPlayer().sendMessage("【BASSAPS ボット】 コマンドは『/help』で確認できます。 ・/id 残骸 ・/craft ・/cosmetic ・/jade ・/wm 1行目||2行目");
            return;
        }

        // Check if command in other chats
        if (trimmed.charAt(0) == '!' || trimmed.charAt(0) == '/') {
            LunarCore.getCommandManager().invoke(getPlayer(), trimmed);
            return;
        }

        // Get target
        if (getPlayer().getServer() == null) return;
        Player target = getPlayer().getServer().getOnlinePlayerByUid(targetUid);

        if (target == null) {
            return;
        }
        
        // Create chat packet
        ChatMessage message = new ChatMessage(this.getPlayer().getUid(), targetUid, trimmed);
        
        // Send to both players
        this.addChatMessage(message);
        target.getChatManager().addChatMessage(message);
    }

    public void sendChat(int targetUid, int emote) {
        if (targetUid == GameConstants.SERVER_CONSOLE_UID) {
            this.addChatMessage(new ChatMessage(this.getPlayer().getUid(), targetUid, emote));
            getPlayer().sendMessage("スタンプを受け取りました！コマンド一覧は /help です。");
            return;
        }
        // Get target
        if (getPlayer().getServer() == null) return;
        Player target = getPlayer().getServer().getOnlinePlayerByUid(targetUid);

        if (target == null) {
            return;
        }

        // Create chat packet
        ChatMessage message = new ChatMessage(this.getPlayer().getUid(), targetUid, emote);
        
        // Send to both players
        this.addChatMessage(message);
        target.getChatManager().addChatMessage(message);
    }
    
}
