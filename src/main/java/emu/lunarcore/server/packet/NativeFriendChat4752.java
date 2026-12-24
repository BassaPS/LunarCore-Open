package emu.lunarcore.server.packet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;

import emu.lunarcore.GameConstants;
import emu.lunarcore.LunarCore;
import emu.lunarcore.game.challenge.ChallengeInstance;
import emu.lunarcore.game.chat.ChatMessage;
import emu.lunarcore.game.friends.FriendList;
import emu.lunarcore.game.player.Player;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;
import us.hebi.quickbuf.Utf8String;

/**
 * Exact 4.7.52 wire codecs for Friend list, Friend login info, Private Chat history,
 * SendMsgCsReq/ScRsp, and RevcMsgScNotify.
 * Every field tag verified against primary 4.7.52 protocol.pb & M7H StarRail.proto.
 */
public final class NativeFriendChat4752 {
    public static final int DEFAULT_BOT_HEAD_ICON = 200150;    // ブラックスワン・追憶 (Black Swan: Recollection)
    public static final int DEFAULT_BOT_HEAD_FRAME = 226004;   // 4.7.52 HeadIconFrame
    public static final int DEFAULT_BOT_PERSONAL_CARD = 253003; // 幻月・フーフー
    public static final int DEFAULT_BOT_CHAT_BUBBLE = 220000;

    public static final String BOT_WELCOME_MESSAGE =
            "bassaps コマンドボットへようこそ！\n"
          + "・/help でコマンド一覧を表示\n"
          + "・/id <キーワード> でアイテム・キャラ・光円錐IDを日本語検索\n"
          + "・/craft で遺物合成素材を一括付与\n"
          + "・/cosmetic でスマホ壁紙・アイコン・カード等を全解放\n"
          + "・/jade で星玉＆チケット付与 / /stamina で開拓力変更";

    private NativeFriendChat4752() {}

    @FunctionalInterface
    private interface Body { void write(ProtoSink out) throws IOException; }

    private static byte[] encode(Body body) {
        var baos = new ByteArrayOutputStream();
        try { body.write(ProtoSink.newInstance(baos)); }
        catch (IOException e) { throw new IllegalStateException("Failed to encode NativeFriendChat4752", e); }
        return baos.toByteArray();
    }

    private static void child(ProtoSink out, int field, byte[] body) throws IOException {
        out.writeUInt32NoTag((field << 3) | 2);
        out.writeUInt32NoTag(body.length);
        out.writeRawBytes(body);
    }

    private static String readStr(ProtoSource in) throws IOException {
        var u = Utf8String.newEmptyInstance();
        in.readString(u);
        return u.toString();
    }

    private static void readUIntList(ProtoSource in, int wt, List<Integer> out) throws IOException {
        if (wt == 0) out.add(in.readUInt32());
        else if (wt == 2) {
            int lim = in.pushLimit(in.readLength());
            while (!in.isAtEnd()) out.add(in.readUInt32());
            in.popLimit(lim);
        }
    }

    // ==================== Friend List (2954) ====================

    /**
     * PlayerSimpleInfo (EPBMGIOIHEI):
     *   1=uid, 2=nickname, 3=level, 4=head_icon, 5=signature, 6=is_banned,
     *   7=online_status (0=OFFLINE, 1=ONLINE), 8=last_active_time, 9=platform (3=PC),
     *   10=platform_uuid, 11=platform_nick, 12=chat_bubble_id,
     *   13=repeated AssistSimpleInfo(1=avatar_id, 2=level, 3=dressed_skin_id, 4=pos),
     *   14=personal_card, 17=gender, 18=update_time.
     */
    private static byte[] encodeBotPlayerSimpleInfo() {
        var info = LunarCore.getConfig().getServerOptions().getServerFriendInfo();
        String name = (info != null && info.getName() != null && !info.getName().isBlank()) ? info.getName() : "bassaps";
        String sig = (info != null && info.getSignature() != null && !info.getSignature().isBlank())
                ? info.getSignature() : "/help でコマンド一覧、/id でID検索";
        int level = (info != null && info.getLevel() > 0) ? info.getLevel() : 70;
        int headIcon = (info != null && info.getHeadIcon() > 0) ? info.getHeadIcon() : DEFAULT_BOT_HEAD_ICON;
        int headFrame = (info != null && info.getHeadIconFrameId() > 0) ? info.getHeadIconFrameId() : DEFAULT_BOT_HEAD_FRAME;
        int personalCard = (info != null && info.getPersonalCardId() > 0) ? info.getPersonalCardId() : DEFAULT_BOT_PERSONAL_CARD;
        int chatBubble = (info != null && info.getChatBubbleId() > 0) ? info.getChatBubbleId() : DEFAULT_BOT_CHAT_BUBBLE;
        long nowSec = System.currentTimeMillis() / 1000L;

        return encode(out -> {
            out.writeUInt32(1, GameConstants.SERVER_CONSOLE_UID);
            out.writeString(2, name);
            out.writeUInt32(3, level);
            out.writeUInt32(4, headIcon);
            out.writeString(5, sig);
            out.writeEnum(7, 1); // FRIEND_ONLINE_STATUS_ONLINE
            out.writeInt64(8, nowSec);
            out.writeEnum(9, 3); // PC
            out.writeUInt32(12, chatBubble);
            if (info != null && info.getDisplayAvatars() != null && !info.getDisplayAvatars().isEmpty()) {
                for (int pos = 0; pos < info.getDisplayAvatars().size(); pos++) {
                    var av = info.getDisplayAvatars().get(pos);
                    int p = pos;
                    child(out, 13, encode(a -> {
                        if (av.getAvatarId() > 0) a.writeUInt32(1, av.getAvatarId());
                        if (av.getLevel() > 0) a.writeUInt32(2, av.getLevel());
                        if (p > 0) a.writeUInt32(4, p);
                    }));
                }
            } else {
                child(out, 13, encode(a -> {
                    a.writeUInt32(1, 1307); // ブラックスワン
                    a.writeUInt32(2, 80);
                }));
            }
            out.writeUInt32(14, personalCard); // 253003 = 幻月・フーフー
            if (headFrame > 0) {
                child(out, 16, encode(hf -> {
                    hf.writeUInt32(1, headFrame);
                    hf.writeInt64(2, NativeHeadFrame4752.LEGACY_OWNERSHIP_EXPIRE_TIME);
                }));
            }
            out.writeInt64(18, nowSec);
        });
    }

    private static byte[] encodeRealPlayerSimpleInfo(Player player) {
        long nowSec = System.currentTimeMillis() / 1000L;
        int personalCard = 253000;
        try {
            personalCard = player.getPriorityAManager().getProgress().getPersonalCardId();
        } catch (RuntimeException ignored) {}
        int finalCard = personalCard > 0 ? personalCard : 253000;
        return encode(out -> {
            out.writeUInt32(1, player.getUid());
            if (player.getName() != null) out.writeString(2, player.getName());
            out.writeUInt32(3, Math.max(1, player.getLevel()));
            out.writeUInt32(4, player.getHeadIcon());
            if (player.getSignature() != null && !player.getSignature().isEmpty()) out.writeString(5, player.getSignature());
            out.writeEnum(7, player.isOnline() ? 1 : 0);
            out.writeInt64(8, nowSec);
            out.writeEnum(9, 3);
            if (player.getChatBubble() > 0) out.writeUInt32(12, player.getChatBubble());
            var assists = player.getAssistAvatars();
            if (assists != null) {
                for (int pos = 0; pos < assists.size(); pos++) {
                    var oid = assists.get(pos);
                    if (oid == null) continue;
                    var av = player.getAvatarById(oid);
                    if (av == null && player.getSession() == null && player.getAvatars() != null) {
                        av = player.getAvatars().loadAvatarByObjectId(oid);
                    }
                    if (av == null) continue;
                    int p = pos;
                    var finalAv = av;
                    child(out, 13, encode(a -> {
                        a.writeUInt32(1, finalAv.getAvatarId());
                        a.writeUInt32(2, finalAv.getLevel());
                        if (p > 0) a.writeUInt32(4, p);
                    }));
                }
            }
            out.writeUInt32(14, finalCard);
            if (player.getHeadIconFrame() > 0) {
                child(out, 16, encode(hf -> {
                    hf.writeUInt32(1, player.getHeadIconFrame());
                    hf.writeInt64(2, NativeHeadFrame4752.LEGACY_OWNERSHIP_EXPIRE_TIME);
                }));
            }
            out.writeInt64(18, nowSec);
        });
    }

    /**
     * GetFriendListInfoScRsp (4.8.51 cmd=2901):
     *   6  = repeated PlayerSimpleInfo (apply/black_list)
     *   8  = retcode
     *   12 = repeated FriendSimpleInfo(3=playing_state, 6=create_time, 9=PlayerSimpleInfo, 12=is_marked, 14=remark_name)
     */
    public static byte[] encodeGetFriendListInfoScRsp(FriendList friendList) {
        Player owner = friendList != null ? friendList.getPlayer() : null;
        var pa = owner != null ? owner.getPriorityAManager().getProgress() : null;
        if (pa != null) pa.normalize();
        long nowSec = System.currentTimeMillis() / 1000L;

        return encode(out -> {
            // 1. Always inject bassaps command bot as permanent online friend
            child(out, 12, encode(f -> {
                f.writeInt64(6, nowSec);
                String remark = pa != null ? pa.getFriendRemarks().getOrDefault(GameConstants.SERVER_CONSOLE_UID, "") : "";
                if (!remark.isEmpty()) f.writeString(14, remark);
                if (pa != null && pa.getMarkedFriendUids().contains(GameConstants.SERVER_CONSOLE_UID)) {
                    f.writeBool(12, true);
                }
                child(f, 9, encodeBotPlayerSimpleInfo());
            }));

            // 2. Real friends
            if (friendList != null && friendList.getServer() != null) {
                for (var friendship : friendList.getFriends().values()) {
                    if (friendship.getFriendUid() == GameConstants.SERVER_CONSOLE_UID) continue;
                    var friend = friendList.getServer().getPlayerByUid(friendship.getFriendUid(), true);
                    if (friend == null) continue;
                    int playingState = 0;
                    if (friend.isOnline()) {
                        ChallengeInstance ci = friend.getInstance(ChallengeInstance.class);
                        if (ci != null) {
                            playingState = switch (ci.getType()) {
                                case STORY, BOSS -> 2;
                                default -> 1;
                            };
                        }
                    }
                    int ps = playingState;
                    child(out, 12, encode(f -> {
                        if (ps > 0) f.writeEnum(3, ps);
                        f.writeInt64(6, nowSec);
                        String remark = pa != null ? pa.getFriendRemarks().getOrDefault(friend.getUid(), "") : "";
                        if (!remark.isEmpty()) f.writeString(14, remark);
                        if (pa != null && pa.getMarkedFriendUids().contains(friend.getUid())) f.writeBool(12, true);
                        child(f, 9, encodeRealPlayerSimpleInfo(friend));
                    }));
                }

                // 3. Blacklist
                if (pa != null) {
                    for (int blackUid : pa.getBlacklistUids()) {
                        if (blackUid == GameConstants.SERVER_CONSOLE_UID) continue;
                        var bp = friendList.getServer().getPlayerByUid(blackUid, true);
                        if (bp != null) child(out, 6, encodeRealPlayerSimpleInfo(bp));
                    }
                }
            }
        });
    }

    /**
     * GetFriendLoginInfoScRsp (4.8.51 cmd=2922):
     *   1=is_allow_other_apply, 3=black_uid_list, 4=friend_uid_list, 7=show_red_dot_flag, 15=retcode.
     */
    public static byte[] encodeGetFriendLoginInfoScRsp(Player player) {
        var pa = player.getPriorityAManager().getProgress();
        pa.normalize();
        Set<Integer> friendUids = new LinkedHashSet<>();
        friendUids.add(GameConstants.SERVER_CONSOLE_UID);
        if (player.getFriendList() != null) {
            for (int uid : player.getFriendList().toFriendUidArray()) friendUids.add(uid);
        }
        return encode(out -> {
            if (!pa.isForbidOtherApplyFriend()) out.writeBool(1, true);
            for (int buid : pa.getBlacklistUids()) out.writeUInt32(3, buid);
            for (int fuid : friendUids) out.writeUInt32(4, fuid);
        });
    }

    // ==================== Chat Send / Receive / History ====================

    public record SendMsgRequest(List<Integer> targetUids, int chatType, int msgType, String text, int emojiId) {}

    /**
     * SendMsgCsReq (4.8.51 cmd=3908):
     *   3 = repeated uint32 target_list, 5 = MessageChatData(1=msg_type, 2=ChatData(103=chat_msg, 104=emoji_id)),
     *   6 = chat_type.
     */
    public static SendMsgRequest parseSendMsgCsReq(byte[] data) throws IOException {
        List<Integer> targets = new ArrayList<>();
        int chatType = 1, msgType = 0, emojiId = 0;
        String text = "";
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            for (int tag; (tag = in.readTag()) != 0;) {
                int f = tag >>> 3, wt = tag & 7;
                if (f == 3) {
                    readUIntList(in, wt, targets);
                } else if (f == 6 && wt == 0) {
                    chatType = in.readUInt32();
                } else if (f == 5 && wt == 2) {
                    int lim = in.pushLimit(in.readLength());
                    for (int t2; (t2 = in.readTag()) != 0;) {
                        int f2 = t2 >>> 3, wt2 = t2 & 7;
                        if (f2 == 1 && wt2 == 0) {
                            msgType = in.readUInt32();
                        } else if (f2 == 2 && wt2 == 2) {
                            int lim2 = in.pushLimit(in.readLength());
                            for (int t3; (t3 = in.readTag()) != 0;) {
                                int f3 = t3 >>> 3, wt3 = t3 & 7;
                                if (f3 == 103 && wt3 == 2) text = readStr(in);
                                else if (f3 == 104 && wt3 == 0) emojiId = in.readUInt32();
                                else if (!in.skipField(t3)) break;
                            }
                            in.popLimit(lim2);
                        } else if (!in.skipField(t2)) break;
                    }
                    in.popLimit(lim);
                } else if (!in.skipField(tag)) break;
            }
        }
        if (text != null) text = text.replace("\0", "").trim();
        if (msgType == 0) {
            if (text != null && !text.isEmpty()) msgType = 1;
            else if (emojiId > 0) msgType = 2;
        }
        return new SendMsgRequest(targets, chatType, msgType, text == null ? "" : text, emojiId);
    }

    /** SendMsgScRsp (4.8.51 cmd=3901): 11 = end_time, 14 = retcode. */
    public static byte[] encodeSendMsgScRsp(int retcode) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(14, retcode);
        });
    }

    /**
     * ChatMessageData (LEBJPFBMOJM):
     *   4 = uint64 create_time (unix seconds),
     *   9 = repeated MessageChatData(1 = msg_type, 2 = ChatData(103 = chat_msg, 104 = emoji_id)),
     *   10 = EKNABKLPEEL(1 = 1 [PLAYER], 2 = fromUid).
     */
    public static byte[] encodeChatMessageData(int fromUid, String text, int emojiId, long timeMillis) {
        long sec = timeMillis > 10_000_000_000L ? (timeMillis / 1000L) : Math.max(1L, timeMillis);
        return encode(out -> {
            out.writeUInt64(4, sec);
            child(out, 9, encode(mc -> {
                if (emojiId > 0 && (text == null || text.isEmpty())) {
                    mc.writeEnum(1, 2); // MSG_TYPE_EMOJI
                    child(mc, 2, encode(cd -> cd.writeUInt32(104, emojiId)));
                } else {
                    mc.writeEnum(1, 1); // MSG_TYPE_CUSTOM_TEXT
                    child(mc, 2, encode(cd -> cd.writeString(103, text == null ? "" : text)));
                }
            }));
            child(out, 10, encode(sender -> {
                sender.writeEnum(1, 1); // HCMEILLLKBD_JDOAIPKBIPE (Player/Contact)
                sender.writeUInt32(2, fromUid);
            }));
        });
    }

    /**
     * RevcMsgScNotify (4.8.51 cmd=3916):
     *   7 = chat_type (1 = CHAT_TYPE_PRIVATE),
     *   8 = source_uid (conversation partner UID),
     *   13 = ChatMessageData (LEBJPFBMOJM).
     */
    public static byte[] encodeRevcMsgScNotify(int sourceUid, ChatMessage message) {
        return encode(out -> {
            out.writeEnum(7, 1); // CHAT_TYPE_PRIVATE
            out.writeUInt32(8, sourceUid);
            child(out, 13, encodeChatMessageData(message.getFromUid(), message.getText(), message.getEmote(), message.getTime()));
        });
    }

    public record PrivateChatHistoryReq(int targetSide, int contactSide) {}

    /** GetPrivateChatHistoryCsReq (4.8.51 cmd=3960): 6 = contact_side, 15 = target_side. */
    public static PrivateChatHistoryReq parseGetPrivateChatHistoryCsReq(byte[] data) throws IOException {
        int target = 0, contact = 0;
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            for (int tag; (tag = in.readTag()) != 0;) {
                if (tag == (15 << 3)) target = in.readUInt32();
                else if (tag == (6 << 3)) contact = in.readUInt32();
                else if (!in.skipField(tag)) break;
            }
        }
        return new PrivateChatHistoryReq(target, contact);
    }

    /**
     * GetPrivateChatHistoryScRsp (4.8.51 cmd=3904):
     *   3 = repeated ChatMessageData, 5 = target_side, 10 = contact_side, 13 = retcode.
     */
    public static byte[] encodeGetPrivateChatHistoryScRsp(int contactSide, int targetSide, Collection<ChatMessage> messages) {
        long nowSec = System.currentTimeMillis() / 1000L;
        return encode(out -> {
            if (messages != null && !messages.isEmpty()) {
                for (var m : messages) {
                    child(out, 3, encodeChatMessageData(m.getFromUid(), m.getText(), m.getEmote(), m.getTime()));
                }
            } else if (targetSide == GameConstants.SERVER_CONSOLE_UID) {
                child(out, 3, encodeChatMessageData(GameConstants.SERVER_CONSOLE_UID, BOT_WELCOME_MESSAGE, 0, nowSec));
            }
            if (targetSide > 0) out.writeUInt32(5, targetSide);
            if (contactSide > 0) out.writeUInt32(10, contactSide);
        });
    }
}
