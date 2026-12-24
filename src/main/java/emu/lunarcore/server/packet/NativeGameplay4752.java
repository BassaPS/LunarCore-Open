package emu.lunarcore.server.packet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;

import emu.lunarcore.GameConstants;
import emu.lunarcore.LunarCore;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.avatar.GameAvatar;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.inventory.tabs.InventoryTabType;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.player.PlayerGender;
import emu.lunarcore.game.prioritya.PriorityAGameData;
import org.bson.types.ObjectId;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/**
 * Exact 4.7.52 native wire codecs for v73 playtest fixes:
 * - GetPlayerBoardDataScRsp (2854) including personal card & unlocked card list (fields 2, 13, 14)
 * - ComposeSelectedRelicCsReq (565) / ScRsp (519)
 * - SetAvatarPathCsReq (338) / ScRsp (398) / AvatarPathChangedNotify (397)
 * - DressAvatarSkinCsReq (345) / ScRsp (385) / TakeOffAvatarSkinCsReq (365) / ScRsp (319)
 * - SceneCastSkillCostMpCsReq (1412) / ScRsp (1469)
 * Every field number verified directly against primary 4.7.52 protocol.pb & GameAssembly.dll.
 */
public final class NativeGameplay4752 {

    private NativeGameplay4752() {}

    @FunctionalInterface
    private interface Body { void write(ProtoSink out) throws IOException; }

    private static byte[] encode(Body body) {
        var baos = new ByteArrayOutputStream();
        try { body.write(ProtoSink.newInstance(baos)); }
        catch (IOException e) { throw new IllegalStateException("Failed to encode NativeGameplay4752", e); }
        return baos.toByteArray();
    }

    private static void child(ProtoSink out, int field, byte[] body) throws IOException {
        out.writeUInt32NoTag((field << 3) | 2);
        out.writeUInt32NoTag(body.length);
        out.writeRawBytes(body);
    }

    private static void readUIntList(ProtoSource in, int wt, List<Integer> out) throws IOException {
        if (wt == 0) out.add(in.readUInt32());
        else if (wt == 2) {
            int lim = in.pushLimit(in.readLength());
            while (!in.isAtEnd()) out.add(in.readUInt32());
            in.popLimit(lim);
        }
    }

    private static byte[] encodeItem(GameItem item) {
        // 4.8.51 Item: main_affix_id=1, level=3, item_id=6, num=7, promotion=9, unique_id=11, rank=13
        return encode(out -> {
            if (item.getMainAffix() > 0) out.writeUInt32(1, item.getMainAffix());
            if (item.getLevel() > 0) out.writeUInt32(3, item.getLevel());
            if (item.getItemId() > 0) out.writeUInt32(6, item.getItemId());
            if (item.getCount() > 0) out.writeUInt32(7, item.getCount());
            if (item.getPromotion() > 0) out.writeUInt32(9, item.getPromotion());
            if (item.getInternalUid() > 0) out.writeUInt32(11, item.getInternalUid());
            if (item.getRank() > 0) out.writeUInt32(13, item.getRank());
        });
    }

    private static byte[] encodeItemList(Collection<GameItem> items) {
        return encode(out -> {
            if (items != null) {
                for (GameItem item : items) {
                    if (item != null) child(out, 8, encodeItem(item));
                }
            }
        });
    }

    // ==================== 1. GetPlayerBoardDataScRsp (4.8.51: 2801) ====================

    /**
     * 4.8.51 GetPlayerBoardDataScRsp (2801):
     *   1 = repeated HeadIconData(10=id) (KNINLDPFLMA)
     *   3 = current_personal_card_id (JILIMBHJMOI)
     *   6 = HeadFrameInfo(1=id, 2=expire_time) (NBELAEEDPPE)
     *   7 = repeated uint32 unlocked_personal_card_list (JJDDEKIAOFC)
     *  10 = current_head_icon_id (OFGFEMDHFMO)
     *  12 = repeated uint32 assist_avatar_id_list (KJAABDABLJJ)
     *  13 = retcode
     *  14 = signature (KPDKFJMCJPI)
     *  15 = DisplayAvatarVec(10=is_display, 14=repeated DisplayAvatarData(5=pos, 13=avatar_id))
     */
    public static byte[] encodeGetPlayerBoardDataScRsp(Player player) {
        var pa = player.getPriorityAManager().getProgress();
        pa.normalize();
        int curCard = pa.getPersonalCardId() > 0 ? pa.getPersonalCardId() : 253000;
        boolean isDisplay = pa.isDisplayAvatarInfo();

        Set<Integer> ownedCards = new LinkedHashSet<>(pa.getUnlockedPersonalCards());
        ownedCards.add(253000);
        if (curCard > 0) ownedCards.add(curCard);

        int headFrameId = player.getHeadIconFrame();
        var frameInfo = NativeHeadFrame4752.selectedFrameInfo(headFrameId, GameData.getItemExcelMap());

        byte[] displayVec = encode(v -> {
            if (isDisplay) v.writeBool(10, true);
            for (int i = 0; i < player.getDisplayAvatars().size(); i++) {
                var oid = player.getDisplayAvatars().get(i);
                if (oid == null) continue;
                var av = player.getAvatarById(oid);
                if (av == null) continue;
                int pos = i;
                int avId = av.getAvatarId();
                child(v, 14, encode(da -> {
                    if (pos > 0) da.writeUInt32(5, pos);
                    da.writeUInt32(13, avId);
                }));
            }
        });

        return encode(out -> {
            for (int iconId : player.getUnlocks().getHeadIcons()) {
                if (!emu.lunarcore.game.player.PlayerUnlockData.isValidHeadIcon(iconId)) continue;
                child(out, 1, encode(hi -> hi.writeUInt32(10, iconId)));
            }
            out.writeUInt32(3, curCard);
            if (frameInfo != null && frameInfo.getHeadIconFrameId() > 0) {
                child(out, 6, encode(hf -> {
                    hf.writeUInt32(1, frameInfo.getHeadIconFrameId());
                    if (frameInfo.getHeadFrameExpireTime() != 0) hf.writeInt64(2, frameInfo.getHeadFrameExpireTime());
                }));
            }
            for (int cardId : ownedCards) {
                if (cardId > 0) out.writeUInt32(7, cardId);
            }
            int currentHeadIcon = player.getHeadIcon();
            if (!emu.lunarcore.game.player.PlayerUnlockData.isValidHeadIcon(currentHeadIcon)) {
                currentHeadIcon = emu.lunarcore.GameConstants.DEFAULT_HEAD_ICONS[0];
            }
            if (currentHeadIcon > 0) {
                out.writeUInt32(10, currentHeadIcon);
            }
            for (var oid : player.getAssistAvatars()) {
                if (oid == null) continue;
                var av = player.getAvatarById(oid);
                if (av != null) out.writeUInt32(12, av.getAvatarId());
            }
            if (player.getSignature() != null && !player.getSignature().isEmpty()) {
                out.writeString(14, player.getSignature());
            }
            child(out, 15, displayVec);
        });
    }

    // ==================== 2. ComposeSelectedRelic (4.8.51) ====================

    public record ComposeSelectedRelicReq(int composeId, int composeRelicId, int count, int mainAffixId, int[] subAffixIds) {}

    /**
     * 4.8.51 ComposeSelectedRelicCsReq:
     *   1 = count, 3 = compose_relic_id (GFCILBNJLEK), 7 = sub_affix_list (BGJBAOLJHKA),
     *  10 = compose_id (FMJALBEHKAI), 15 = main_affix_id.
     */
    public static ComposeSelectedRelicReq parseComposeSelectedRelicCsReq(byte[] data) throws IOException {
        int composeId = 0, relicId = 0, count = 0, mainAffixId = 0;
        List<Integer> subs = new ArrayList<>();
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            for (int tag; (tag = in.readTag()) != 0;) {
                int f = tag >>> 3, wt = tag & 7;
                if (f == 1 && wt == 0) count = in.readUInt32();
                else if (f == 3 && wt == 0) relicId = in.readUInt32();
                else if (f == 7) readUIntList(in, wt, subs);
                else if (f == 10 && wt == 0) composeId = in.readUInt32();
                else if (f == 15 && wt == 0) mainAffixId = in.readUInt32();
                else if (!in.skipField(tag)) break;
            }
        }
        int[] subArr = subs.stream().filter(v -> v > 0).mapToInt(Integer::intValue).toArray();
        return new ComposeSelectedRelicReq(composeId, relicId, count, mainAffixId, subArr);
    }

    /** 4.8.51 ComposeSelectedRelicScRsp: 6 = ItemList, 9 = compose_id, 11 = retcode. */
    public static byte[] encodeComposeSelectedRelicScRsp(int retcode, int composeId, Collection<GameItem> returnList) {
        return encode(out -> {
            child(out, 6, encodeItemList(returnList));
            if (composeId > 0) out.writeUInt32(9, composeId);
            if (retcode != 0) out.writeUInt32(11, retcode);
        });
    }

    // ==================== 3. SetAvatarPath (4.8.51: 317 / 322 / 382) ====================

    /** SetAvatarPathCsReq (4.8.51 cmd=317 HGCKEBEHCMJ): 4 = avatar_id (HNOHHOEPFHC). */
    public static int parseSetAvatarPathCsReq(byte[] data) throws IOException {
        if (data == null || data.length == 0) return 0;
        var in = ProtoSource.newInstance(data);
        for (int tag; (tag = in.readTag()) != 0;) {
            if ((tag >>> 3) == 4 && (tag & 7) == 0) return in.readEnum();
            if (!in.skipField(tag)) break;
        }
        return 0;
    }

    /** SetAvatarPathScRsp (4.8.51 cmd=322 CNHHAPIMKPM): 2 = retcode, 6 = avatar_id (HNOHHOEPFHC). */
    public static byte[] encodeSetAvatarPathScRsp(int retcode, int pathId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(2, retcode);
            if (pathId > 0) out.writeEnum(6, pathId);
        });
    }

    /** AvatarPathChangedNotify (4.8.51 cmd=382 EBGAANBOBAH): 5 = changed_avatar_type (AJJHGEEDLEH), 10 = base_avatar_id (OPCJCDKMJEI). */
    public static byte[] encodeAvatarPathChangedNotify(int baseAvatarId, int changedAvatarType) {
        return encode(out -> {
            if (changedAvatarType > 0) out.writeEnum(5, changedAvatarType);
            if (baseAvatarId > 0) out.writeUInt32(10, baseAvatarId);
        });
    }

    // ==================== 4. DressAvatarSkin / TakeOffAvatarSkin (4.8.51) ====================

    public record DressSkinReq(int avatarId, int skinId) {}

    /** 4.8.51 DressAvatarSkinCsReq: 7 = avatar_id, 13 = skin_id (LPIEBCJHOBG). */
    public static DressSkinReq parseDressAvatarSkinCsReq(byte[] data) throws IOException {
        int avatarId = 0, skinId = 0;
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            for (int tag; (tag = in.readTag()) != 0;) {
                int f = tag >>> 3, wt = tag & 7;
                if (f == 7 && wt == 0) avatarId = in.readUInt32();
                else if (f == 13 && wt == 0) skinId = in.readUInt32();
                else if (!in.skipField(tag)) break;
            }
        }
        return new DressSkinReq(avatarId, skinId);
    }

    /** 4.8.51 DressAvatarSkinScRsp: 1 = retcode. */
    public static byte[] encodeDressAvatarSkinScRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(1, retcode); });
    }

    /** 4.8.51 TakeOffAvatarSkinCsReq: 2 = avatar_id. */
    public static int parseTakeOffAvatarSkinCsReq(byte[] data) throws IOException {
        if (data == null || data.length == 0) return 0;
        var in = ProtoSource.newInstance(data);
        for (int tag; (tag = in.readTag()) != 0;) {
            if ((tag >>> 3) == 2 && (tag & 7) == 0) return in.readUInt32();
            if (!in.skipField(tag)) break;
        }
        return 0;
    }

    /** 4.8.51 TakeOffAvatarSkinScRsp: 3 = retcode. */
    public static byte[] encodeTakeOffAvatarSkinScRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(3, retcode); });
    }

    // ==================== 5. SceneCastSkillCostMp (4.8.51: 1437 / 1454 / 1475) ====================

    public record CastSkillCostMpReq(int attackedGroupId, int skillIndex, int casterId) {}

    /** SceneCastSkillCostMpCsReq (4.8.51 cmd=1437): 7 = attacked_group_id (KILNLIBFEFL), 9 = caster_id, 13 = skill_index. */
    public static CastSkillCostMpReq parseSceneCastSkillCostMpCsReq(byte[] data) throws IOException {
        int groupId = 0, skillIndex = 0, casterId = 0;
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            for (int tag; (tag = in.readTag()) != 0;) {
                int f = tag >>> 3, wt = tag & 7;
                if (f == 7 && wt == 0) groupId = in.readUInt32();
                else if (f == 9 && wt == 0) casterId = in.readUInt32();
                else if (f == 13 && wt == 0) skillIndex = in.readUInt32();
                else if (!in.skipField(tag)) break;
            }
        }
        return new CastSkillCostMpReq(groupId, skillIndex, casterId);
    }

    /** SceneCastSkillCostMpScRsp (4.8.51 cmd=1454): 3 = retcode, 8 = attacked_group_id (KILNLIBFEFL). */
    public static byte[] encodeSceneCastSkillCostMpScRsp(int retcode, int attackedGroupId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(3, retcode);
            if (attackedGroupId > 0) out.writeUInt32(8, attackedGroupId);
        });
    }

    /** SceneCastSkillMpUpdateScNotify (4.8.51 cmd=1475): 4 = mp, 13 = attacked_group_id. */
    public static byte[] encodeSceneCastSkillMpUpdateScNotify(int attackedGroupId, int mp) {
        return encode(out -> {
            if (mp > 0) out.writeUInt32(4, mp);
            if (attackedGroupId > 0) out.writeUInt32(13, attackedGroupId);
        });
    }

    // ==================== 6. InteractProp (4.8.51: 1416 / 1488) ====================

    public record InteractPropReq(int interactId, int propEntityId, long extra) {}

    /**
     * 4.8.51 InteractPropCsReq (1416):
     *   1 = prop_entity_id (IKCGEKBLABP), 4 = interact_id (PFDCJEDBHHA), 10 = runtime_id (uint64).
     * Falls back to legacy fields (8 = prop_entity_id, 15 = interact_id) if both 1 and 4 are absent.
     */
    public static InteractPropReq parseInteractPropCsReq(byte[] data) throws IOException {
        int interactId = 0, propEntityId = 0;
        int legacyInteract = 0, legacyEntity = 0;
        long extra = 0L;
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            for (int tag; (tag = in.readTag()) != 0;) {
                int f = tag >>> 3, wt = tag & 7;
                if (f == 1 && wt == 0) propEntityId = in.readUInt32();
                else if (f == 4 && wt == 0) interactId = in.readUInt32();
                else if (f == 10 && wt == 0) extra = in.readUInt64();
                else if (f == 8 && wt == 0) legacyEntity = in.readUInt32();
                else if (f == 15 && wt == 0) legacyInteract = in.readUInt32();
                else if (!in.skipField(tag)) break;
            }
        }
        if (interactId == 0 && propEntityId == 0 && (legacyInteract != 0 || legacyEntity != 0)) {
            interactId = legacyInteract;
            propEntityId = legacyEntity;
        }
        return new InteractPropReq(interactId, propEntityId, extra);
    }

    /** 4.8.51 InteractPropScRsp (1488): 2 = retcode, 3 = prop_state (EGONNGOPKDK), 8 = prop_entity_id (IKCGEKBLABP). */
    public static byte[] encodeInteractPropScRsp(int retcode, int propEntityId, int propState) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(2, retcode);
            if (propState > 0) out.writeUInt32(3, propState);
            if (propEntityId > 0) out.writeUInt32(8, propEntityId);
        });
    }

    // ==================== 7. Phone Data / Theme / Chat Bubble (4.8.51) ====================

    /**
     * 4.8.51 GetPhoneDataScRsp (5101):
     *   1 = cur_chat_bubble (CJHEEDBDBFI)
     *   7 = repeated owned_chat_bubbles (BDKMEAONMNL)
     *   8 = cur_phone_case (PDEKPDDNEJF)
     *  10 = retcode
     *  11 = repeated owned_phone_cases (CLKCICPABPO)
     *  12 = cur_phone_theme (DBDNEGNLNBL)
     *  14 = repeated owned_phone_themes (IMLCJMEPILI)
     */
    public static byte[] encodeGetPhoneDataScRsp(Player player) {
        int curBubble = player.getChatBubble() > 0 ? player.getChatBubble() : 220000;
        int curTheme = player.getPhoneTheme() > 0 ? player.getPhoneTheme() : 221000;
        int curCase = player.getPhoneCase();
        if (curCase <= 0) {
            try { curCase = player.getMiscSystemsManager().getProgress().getSelectedPhoneCase(); } catch (RuntimeException ignored) {}
        }
        if (curCase <= 0) curCase = 254000;

        Set<Integer> bubbles = new LinkedHashSet<>();
        bubbles.add(220000);
        if (curBubble > 0) bubbles.add(curBubble);
        for (int id : player.getUnlocks().getChatBubbles()) if (id > 0) bubbles.add(id);

        Set<Integer> cases = new LinkedHashSet<>();
        cases.add(254000);
        if (curCase > 0) cases.add(curCase);
        for (int id : player.getUnlocks().getPhoneCases()) if (id > 0) cases.add(id);

        Set<Integer> themes = new LinkedHashSet<>();
        themes.add(221000);
        if (curTheme > 0) themes.add(curTheme);
        for (int id : player.getUnlocks().getPhoneThemes()) if (id > 0) themes.add(id);

        int finalCase = curCase;
        return encode(out -> {
            out.writeUInt32(1, curBubble);
            for (int id : bubbles) out.writeUInt32(7, id);
            out.writeUInt32(8, finalCase);
            for (int id : cases) out.writeUInt32(11, id);
            out.writeUInt32(12, curTheme);
            for (int id : themes) out.writeUInt32(14, id);
        });
    }

    /** 4.8.51 SelectChatBubbleScRsp: 1 = retcode, 3 = mk_chat_bubble, 10 = cur_chat_bubble. */
    public static byte[] encodeSelectChatBubbleScRsp(int retcode, int mkBubbleId, int curBubbleId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            if (mkBubbleId > 0) out.writeUInt32(3, mkBubbleId);
            if (curBubbleId > 0) out.writeUInt32(10, curBubbleId);
        });
    }

    /** 4.8.51 SelectPhoneThemeScRsp: 4 = mk_phone_theme, 5 = cur_phone_theme, 10 = retcode. */
    public static byte[] encodeSelectPhoneThemeScRsp(int retcode, int mkThemeId, int curThemeId) {
        return encode(out -> {
            if (mkThemeId > 0) out.writeUInt32(4, mkThemeId);
            if (curThemeId > 0) out.writeUInt32(5, curThemeId);
            if (retcode != 0) out.writeUInt32(10, retcode);
        });
    }

    // ==================== 8. Player Outfit Equip (4.8.51: 355 / 386) ====================

    public static final int CMD_SET_PLAYER_OUTFIT_CS_REQ = 355; // OJCGDHHEGCJ
    public static final int CMD_SET_PLAYER_OUTFIT_SC_RSP = 386; // CJICCPDKOHF

    /** 4.8.51 SetPlayerOutfitCsReq (355 OJCGDHHEGCJ): 15 = CJLCPMDGIBO { 1 = repeated uint32 outfit_id_list }. */
    public static List<Integer> parseSetPlayerOutfitCsReq(byte[] data) throws IOException {
        List<Integer> out = new ArrayList<>();
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            for (int tag; (tag = in.readTag()) != 0;) {
                int f = tag >>> 3, wt = tag & 7;
                if (f == 15 && wt == 2) {
                    int lim = in.pushLimit(in.readLength());
                    for (int t2; (t2 = in.readTag()) != 0;) {
                        int f2 = t2 >>> 3, wt2 = t2 & 7;
                        if (f2 == 1) readUIntList(in, wt2, out);
                        else if (!in.skipField(t2)) break;
                    }
                    in.popLimit(lim);
                } else if (!in.skipField(tag)) break;
            }
        }
        return out;
    }

    /** 4.8.51 SetPlayerOutfitScRsp (386 CJICCPDKOHF): 7 = retcode. */
    public static byte[] encodeSetPlayerOutfitScRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(7, retcode); });
    }

    // ==================== 9. UpdatePlayerSetting (92 / 72) & Badges (10114 / 7174) ====================

    public static final int CMD_UPDATE_PLAYER_SETTING_CS_REQ = 92;  // DisplayDiaryReq (KLDMCHLFPDL)
    public static final int CMD_UPDATE_PLAYER_SETTING_SC_RSP = 39;  // UpdatePlayerSettingScRsp (OGPOBJMBBLE)
    public static final int CMD_GET_BADGE_INFO_CS_REQ = 10120;      // GetBadgeInfoCsReq
    public static final int CMD_GET_BADGE_INFO_SC_RSP = 7180;       // GetBadgeInfoScRsp

    public record PlayerSettingReq(byte[] rawSettingBytes, Map<Integer, Boolean> boolFields) {}

    /** DisplayDiaryReq / UpdatePlayerSettingCsReq (92): 1 = OINGMPMHDKF. */
    public static PlayerSettingReq parseUpdatePlayerSettingCsReq(byte[] data) throws IOException {
        byte[] raw = new byte[0];
        Map<Integer, Boolean> bools = new LinkedHashMap<>();
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            for (int tag; (tag = in.readTag()) != 0;) {
                int f = tag >>> 3, wt = tag & 7;
                if (f == 1 && wt == 2) {
                    int len = in.readLength();
                    raw = new byte[len];
                    in.readRawBytes(raw, 0, len);
                    var sub = ProtoSource.newInstance(raw);
                    for (int t2; (t2 = sub.readTag()) != 0;) {
                        int f2 = t2 >>> 3, wt2 = t2 & 7;
                        if (wt2 == 0) {
                            bools.put(f2, sub.readUInt32() != 0);
                        } else if (!sub.skipField(t2)) break;
                    }
                } else if (!in.skipField(tag)) break;
            }
        }
        return new PlayerSettingReq(raw, bools);
    }

    /** 4.8.51 UpdatePlayerSettingScRsp: 8 = OINGMPMHDKF, 9 = retcode. */
    public static byte[] encodeUpdatePlayerSettingScRsp(int retcode, byte[] rawSettingBytes) {
        return encode(out -> {
            if (rawSettingBytes != null && rawSettingBytes.length > 0) child(out, 8, rawSettingBytes);
            if (retcode != 0) out.writeUInt32(9, retcode);
        });
    }

    /**
     * GetBadgeInfoScRsp (7174):
     *   12 = retcode
     *   13 = JEGMGPOFHGG { 10 = repeated FGLAJHMCJLL { 1 = expire_time (int64), 13 = badge_id (uint32) } }
     */
    public static byte[] encodeGetBadgeInfoScRsp(int retcode, Collection<Integer> badgeIds) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(12, retcode);
            if (badgeIds != null && !badgeIds.isEmpty()) {
                child(out, 13, encode(info -> {
                    for (int bid : badgeIds) {
                        if (bid <= 0) continue;
                        child(info, 10, encode(b -> {
                            b.writeInt64(1, NativeHeadFrame4752.LEGACY_OWNERSHIP_EXPIRE_TIME);
                            b.writeUInt32(13, bid);
                        }));
                    }
                }));
            }
        });
    }

    // ==================== 10. Star Rail Pass / 巡星ビザ GetPlayerDetailInfoScRsp (2942) ====================

    private static List<GameAvatar> resolveShowcaseAvatars(Player player, List<ObjectId> pinned, int limit, Set<Integer> excludeIds) {
        List<GameAvatar> list = new ArrayList<>();
        Set<Integer> seen = new LinkedHashSet<>();
        if (pinned != null) {
            for (ObjectId oid : pinned) {
                if (oid == null || list.size() >= limit) continue;
                GameAvatar av = player.getAvatarById(oid);
                if (av == null && player.getSession() == null && player.getAvatars() != null) {
                    av = player.getAvatars().loadAvatarByObjectId(oid);
                }
                if (av != null && seen.add(av.getAvatarId())) list.add(av);
            }
        }
        if (list.isEmpty() && player.getAvatars() != null) {
            List<GameAvatar> all = new ArrayList<>();
            for (GameAvatar av : player.getAvatars()) all.add(av);
            all.sort((a, b) -> {
                int c = Integer.compare(b.getLevel(), a.getLevel());
                if (c != 0) return c;
                return Integer.compare(b.getAvatarId(), a.getAvatarId());
            });
            for (GameAvatar av : all) {
                if (list.size() >= limit) break;
                if (excludeIds != null && excludeIds.contains(av.getAvatarId())) continue;
                if (seen.add(av.getAvatarId())) list.add(av);
            }
            if (list.size() < limit) {
                for (GameAvatar av : all) {
                    if (list.size() >= limit) break;
                    if (seen.add(av.getAvatarId())) list.add(av);
                }
            }
        }
        return list;
    }

    /**
     * 4.8.51 GetPlayerDetailInfoScRsp: 7 = PlayerDetailInfo, 15 = retcode.
     * PlayerDetailInfo: 1=level, 2=assist_avatar_list, 3=head_icon, 4=uid, 7=signature, 8=world_level,
     *   9=platform(3=PC), 10=showDisplayAvatars, 12=PlayerRecordInfo, 13=birthday, 14=chatBubble, 15=nickname,
     *   180=CJLCPMDGIBO, 471=HeadFrameInfo, 524=OHKDPNBGPOA, 658=personal_card_id, 827=display_avatar_list, 1257=gender.
     */
    public static byte[] encodeGetPlayerDetailInfoScRsp(Player player) {
        if (player == null) {
            return encode(out -> out.writeUInt32(15, 1));
        }
        var pa = player.getPriorityAManager().getProgress();
        pa.normalize();

        int avatarCount = player.getAvatars() != null ? player.getAvatars().getAvatarCount() : 0;
        int lcCount = 0;
        if (player.getInventory() != null && player.getInventory().getTab(InventoryTabType.EQUIPMENT) != null) {
            lcCount = player.getInventory().getTab(InventoryTabType.EQUIPMENT).getSize();
        }
        int bookCount = Math.max(350, GameData.getItemExcelMap().size() / 12);
        int musicCount = Math.max(120, GameData.getBackGroundMusicExcelMap().size());
        int achievementCount = Math.max(1050, Math.min(1350, GameData.getQuestExcelMap().size()));

        int personalCard = pa.getPersonalCardId() > 0 ? pa.getPersonalCardId() : 253000;
        int headFrame = player.getHeadIconFrame();
        if (headFrame <= 0 && !player.getUnlocks().getHeadIconFrames().isEmpty()) {
            headFrame = player.getUnlocks().getHeadIconFrames().iterator().nextInt();
        }
        int finalHeadFrame = headFrame;
        int chatBubble = player.getChatBubble() > 0 ? player.getChatBubble() : 220000;
        int genderVal = (player.getGender() == PlayerGender.GENDER_WOMAN) ? 2 : 1;

        List<GameAvatar> assists = resolveShowcaseAvatars(player, player.getAssistAvatars(), 3, null);
        Set<Integer> assistIds = new LinkedHashSet<>();
        for (var av : assists) assistIds.add(av.getAvatarId());
        List<GameAvatar> displays = resolveShowcaseAvatars(player, player.getDisplayAvatars(), 5, assistIds);

        List<Integer> outfits = pa.getEquippedPlayerOutfits();
        int finalAvatarCount = Math.max(1, avatarCount);
        int finalLcCount = Math.max(1, lcCount);

        byte[] detail = encode(d -> {
            d.writeUInt32(1, Math.max(1, player.getLevel()));
            for (int i = 0; i < assists.size(); i++) {
                var proto = assists.get(i).toDisplayAvatarProto();
                proto.setPos(i);
                child(d, 2, proto.toByteArray());
            }
            d.writeUInt32(3, player.getHeadIcon());
            d.writeUInt32(4, player.getUid());
            if (player.getSignature() != null && !player.getSignature().isEmpty()) {
                d.writeString(7, player.getSignature());
            }
            d.writeUInt32(8, player.getWorldLevel());
            d.writeEnum(9, 3); // PC
            d.writeBool(10, pa.isDisplayAvatarInfo());
            child(d, 12, encode(r -> {
                r.writeUInt32(1, finalAvatarCount);
                r.writeUInt32(3, bookCount);
                r.writeUInt32(4, musicCount);
                r.writeUInt32(5, finalAvatarCount);
                r.writeUInt32(7, 99999);
                r.writeUInt32(8, finalLcCount);
                child(r, 12, encode(c -> {
                    c.writeUInt32(4, 36);
                    c.writeUInt32(10, 12);
                    c.writeUInt32(11, 12);
                    c.writeUInt32(12, 100);
                    c.writeUInt32(14, 100);
                }));
                r.writeUInt32(13, achievementCount);
                r.writeUInt32(14, 12);
            }));
            if (player.getBirthday() > 0) d.writeUInt32(13, player.getBirthday());
            d.writeUInt32(14, chatBubble);
            if (player.getName() != null) d.writeString(15, player.getName());
            if (outfits != null && !outfits.isEmpty()) {
                child(d, 180, encode(o -> {
                    for (int oid : outfits) if (oid > 0) o.writeUInt32(1, oid);
                }));
            }
            if (finalHeadFrame > 0) {
                child(d, 471, encode(hf -> {
                    hf.writeUInt32(1, finalHeadFrame);
                    hf.writeInt64(2, NativeHeadFrame4752.LEGACY_OWNERSHIP_EXPIRE_TIME);
                }));
            }
            child(d, 524, encode(s -> {
                if (pa.isDisplayRecordEnabled()) s.writeBool(4, true);
                if (pa.isDisplayCollectionEnabled()) s.writeBool(7, true);
                if (pa.isDisplayOnlineStatusEnabled()) s.writeBool(15, true);
                if (pa.isDisplayDiaryEnabled()) s.writeBool(1, true);
                if (pa.isDisplayHeadFrameEnabled()) s.writeBool(14, true);
            }));
            d.writeUInt32(658, personalCard);
            for (int i = 0; i < displays.size(); i++) {
                var proto = displays.get(i).toDisplayAvatarProto();
                proto.setPos(i);
                child(d, 827, proto.toByteArray());
            }
            d.writeUInt32(1257, genderVal);
        });

        return encode(out -> child(out, 7, detail));
    }

    /** Full 4.8.51 GetPlayerDetailInfoScRsp for the virtual bassaps command bot (UID 99). */
    public static byte[] encodeBotPlayerDetailInfoScRsp() {
        var info = LunarCore.getConfig().getServerOptions().getServerFriendInfo();
        String name = (info != null && info.getName() != null && !info.getName().isBlank()) ? info.getName() : "bassaps";
        String sig = (info != null && info.getSignature() != null && !info.getSignature().isBlank())
                ? info.getSignature() : "/help でコマンド一覧、/id でID検索";
        int level = (info != null && info.getLevel() > 0) ? info.getLevel() : 70;
        int headIcon = (info != null && info.getHeadIcon() > 0) ? info.getHeadIcon() : NativeFriendChat4752.DEFAULT_BOT_HEAD_ICON;
        int headFrame = (info != null && info.getHeadIconFrameId() > 0) ? info.getHeadIconFrameId() : NativeFriendChat4752.DEFAULT_BOT_HEAD_FRAME;
        int personalCard = (info != null && info.getPersonalCardId() > 0) ? info.getPersonalCardId() : NativeFriendChat4752.DEFAULT_BOT_PERSONAL_CARD;
        int chatBubble = (info != null && info.getChatBubbleId() > 0) ? info.getChatBubbleId() : NativeFriendChat4752.DEFAULT_BOT_CHAT_BUBBLE;

        byte[] detail = encode(d -> {
            d.writeUInt32(1, level);
            d.writeUInt32(3, headIcon);
            d.writeUInt32(4, GameConstants.SERVER_CONSOLE_UID);
            d.writeString(7, sig);
            d.writeUInt32(8, 6);
            d.writeEnum(9, 3);
            d.writeBool(10, true);
            child(d, 12, encode(r -> {
                r.writeUInt32(1, GameData.getAvatarExcelMap().size());
                r.writeUInt32(3, 450);
                r.writeUInt32(4, Math.max(120, GameData.getBackGroundMusicExcelMap().size()));
                r.writeUInt32(5, GameData.getAvatarExcelMap().size());
                r.writeUInt32(7, 99999);
                r.writeUInt32(8, (int) GameData.getItemExcelMap().values().stream()
                        .filter(emu.lunarcore.data.excel.ItemExcel::isEquipment).count());
                r.writeUInt32(13, 1200);
                r.writeUInt32(14, 12);
            }));
            d.writeUInt32(14, chatBubble);
            d.writeString(15, name);
            if (headFrame > 0) {
                child(d, 471, encode(hf -> {
                    hf.writeUInt32(1, headFrame);
                    hf.writeInt64(2, NativeHeadFrame4752.LEGACY_OWNERSHIP_EXPIRE_TIME);
                }));
            }
            child(d, 524, encode(s -> {
                s.writeBool(1, true);
                s.writeBool(4, true);
                s.writeBool(7, true);
                s.writeBool(14, true);
                s.writeBool(15, true);
            }));
            d.writeUInt32(658, personalCard);
            d.writeUInt32(1257, 2);
        });

        return encode(out -> child(out, 7, detail));
    }

    // ==================== 11. Exchange Shop BuyGoods (4.8.51: 1516 / 1588) ====================

    public record BuyGoodsReq(int goodsId, int interactedPropEntityId, int goodsNum, int[] optionalRewardIds, int itemId, int shopId) {}

    /**
     * 4.8.51 BuyGoodsCsReq (1516 GICAKCOPBBO):
     *   1  = repeated uint32 optional_reward_id_list (ALHBEKKLJKK)
     *   3  = interacted_prop_entity_id (DCABCEOHHNN)
     *   7  = goods_num (PFICEGEEJHE)
     *   8  = shop_id (MCDNNFACGPE)
     *  12  = item_id
     *  15  = goods_id (DNJCAMKKLPB)
     */
    public static BuyGoodsReq parseBuyGoodsCsReq(byte[] data) throws IOException {
        int goodsId = 0, propEntityId = 0, goodsNum = 0, itemId = 0, shopId = 0;
        List<Integer> optional = new ArrayList<>();
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            for (int tag; (tag = in.readTag()) != 0;) {
                int f = tag >>> 3, wt = tag & 7;
                if (f == 1) readUIntList(in, wt, optional);
                else if (f == 3 && wt == 0) propEntityId = in.readUInt32();
                else if (f == 7 && wt == 0) goodsNum = in.readUInt32();
                else if (f == 8 && wt == 0) shopId = in.readUInt32();
                else if (f == 12 && wt == 0) itemId = in.readUInt32();
                else if (f == 15 && wt == 0) goodsId = in.readUInt32();
                else if (!in.skipField(tag)) break;
            }
        }
        int[] optArr = optional.stream().mapToInt(Integer::intValue).toArray();
        return new BuyGoodsReq(goodsId, propEntityId, goodsNum, optArr, itemId, shopId);
    }

    /**
     * 4.8.51 BuyGoodsScRsp (1588):
     *   3  = return_item_list (.ItemList)
     *   5  = goods_id
     *   6  = retcode
     *  12  = goods_buy_times
     *  14  = shop_id
     */
    public static byte[] encodeBuyGoodsScRsp(int retcode, int shopId, int goodsId, int goodsBuyTimes, Collection<GameItem> items) {
        return encode(out -> {
            if (items != null && !items.isEmpty()) {
                child(out, 3, encodeItemList(items));
            }
            if (goodsId > 0) out.writeUInt32(5, goodsId);
            if (retcode != 0) out.writeUInt32(6, retcode);
            if (goodsBuyTimes > 0) out.writeUInt32(12, goodsBuyTimes);
            if (shopId > 0) out.writeUInt32(14, shopId);
        });
    }
}
