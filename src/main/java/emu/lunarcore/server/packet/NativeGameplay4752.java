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
        return encode(out -> {
            if (item.getInternalUid() > 0) out.writeUInt32(4, item.getInternalUid());
            if (item.getCount() > 0) out.writeUInt32(5, item.getCount());
            if (item.getPromotion() > 0) out.writeUInt32(10, item.getPromotion());
            if (item.getRank() > 0) out.writeUInt32(11, item.getRank());
            if (item.getMainAffix() > 0) out.writeUInt32(13, item.getMainAffix());
            if (item.getLevel() > 0) out.writeUInt32(14, item.getLevel());
            if (item.getItemId() > 0) out.writeUInt32(15, item.getItemId());
        });
    }

    private static byte[] encodeItemList(Collection<GameItem> items) {
        return encode(out -> {
            if (items != null) {
                for (GameItem item : items) {
                    if (item != null) child(out, 10, encodeItem(item));
                }
            }
        });
    }

    // ==================== 1. GetPlayerBoardDataScRsp (2854) ====================

    /**
     * GetPlayerBoardDataScRsp (2854):
     *   2 = current_personal_card_id (JILIMBHJMOI)
     *   3 = repeated uint32 assist_avatar_id_list (KJAABDABLJJ)
     *   5 = repeated HeadIconData(14=id) (KNINLDPFLMA)
     *   8 = DisplayAvatarVec(2=repeated DisplayAvatarData(3=avatar_id, 13=pos), 11=is_display)
     *   9 = retcode
     *  10 = signature (KPDKFJMCJPI)
     *  11 = current_head_icon_id (OFGFEMDHFMO)
     *  13 = HeadFrameInfo(1=id, 2=expire_time) (NBELAEEDPPE)
     *  14 = repeated uint32 unlocked_personal_card_list (JJDDEKIAOFC -> InventoryModule._AddUniqueItems)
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
            for (int i = 0; i < player.getDisplayAvatars().size(); i++) {
                var oid = player.getDisplayAvatars().get(i);
                if (oid == null) continue;
                var av = player.getAvatarById(oid);
                if (av == null) continue;
                int pos = i;
                int avId = av.getAvatarId();
                child(v, 2, encode(da -> {
                    da.writeUInt32(3, avId);
                    if (pos > 0) da.writeUInt32(13, pos);
                }));
            }
            if (isDisplay) v.writeBool(11, true);
        });

        return encode(out -> {
            out.writeUInt32(2, curCard);
            for (var oid : player.getAssistAvatars()) {
                if (oid == null) continue;
                var av = player.getAvatarById(oid);
                if (av != null) out.writeUInt32(3, av.getAvatarId());
            }
            for (int iconId : player.getUnlocks().getHeadIcons()) {
                if (!emu.lunarcore.game.player.PlayerUnlockData.isValidHeadIcon(iconId)) continue;
                child(out, 5, encode(hi -> hi.writeUInt32(14, iconId)));
            }
            child(out, 8, displayVec);
            if (player.getSignature() != null && !player.getSignature().isEmpty()) {
                out.writeString(10, player.getSignature());
            }
            int currentHeadIcon = player.getHeadIcon();
            if (!emu.lunarcore.game.player.PlayerUnlockData.isValidHeadIcon(currentHeadIcon)) {
                currentHeadIcon = emu.lunarcore.GameConstants.DEFAULT_HEAD_ICONS[0];
            }
            if (currentHeadIcon > 0) {
                out.writeUInt32(11, currentHeadIcon);
            }
            if (frameInfo != null && frameInfo.getHeadIconFrameId() > 0) {
                child(out, 13, encode(hf -> {
                    hf.writeUInt32(1, frameInfo.getHeadIconFrameId());
                    if (frameInfo.getHeadFrameExpireTime() != 0) hf.writeInt64(2, frameInfo.getHeadFrameExpireTime());
                }));
            }
            for (int cardId : ownedCards) {
                if (cardId > 0) out.writeUInt32(14, cardId);
            }
        });
    }

    // ==================== 2. ComposeSelectedRelic (565 / 519) ====================

    public record ComposeSelectedRelicReq(int composeId, int composeRelicId, int count, int mainAffixId, int[] subAffixIds) {}

    /**
     * ComposeSelectedRelicCsReq (565):
     *   1 = ItemCostList CALBOEFJGDB
     *   3 = compose_id (FMJALBEHKAI)
     *   6 = ItemCostList FIJLAMLBBPF
     *   9 = main_affix_id
     *  10 = repeated uint32 compose_sub_affix_list (BGJBAOLJHKA)
     *  11 = compose_relic_id (GFCILBNJLEK)
     *  13 = count
     */
    public static ComposeSelectedRelicReq parseComposeSelectedRelicCsReq(byte[] data) throws IOException {
        int composeId = 0, relicId = 0, count = 0, mainAffixId = 0;
        List<Integer> subs = new ArrayList<>();
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            for (int tag; (tag = in.readTag()) != 0;) {
                int f = tag >>> 3, wt = tag & 7;
                if (f == 3 && wt == 0) composeId = in.readUInt32();
                else if (f == 9 && wt == 0) mainAffixId = in.readUInt32();
                else if (f == 10) readUIntList(in, wt, subs);
                else if (f == 11 && wt == 0) relicId = in.readUInt32();
                else if (f == 13 && wt == 0) count = in.readUInt32();
                else if (!in.skipField(tag)) break;
            }
        }
        int[] subArr = subs.stream().filter(v -> v > 0).mapToInt(Integer::intValue).toArray();
        return new ComposeSelectedRelicReq(composeId, relicId, count, mainAffixId, subArr);
    }

    /**
     * ComposeSelectedRelicScRsp (519):
     *   4 = retcode, 7 = compose_id (FMJALBEHKAI), 14 = ItemList (KKPHMOIGOMA)
     */
    public static byte[] encodeComposeSelectedRelicScRsp(int retcode, int composeId, Collection<GameItem> returnList) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(4, retcode);
            if (composeId > 0) out.writeUInt32(7, composeId);
            child(out, 14, encodeItemList(returnList));
        });
    }

    // ==================== 3. SetAvatarPath (338 / 398 / 397) ====================

    /** SetAvatarPathCsReq (338 HGCKEBEHCMJ): 14 = avatar_id (HNOHHOEPFHC). */
    public static int parseSetAvatarPathCsReq(byte[] data) throws IOException {
        if (data == null || data.length == 0) return 0;
        var in = ProtoSource.newInstance(data);
        for (int tag; (tag = in.readTag()) != 0;) {
            if ((tag >>> 3) == 14 && (tag & 7) == 0) return in.readEnum();
            if (!in.skipField(tag)) break;
        }
        return 0;
    }

    /** SetAvatarPathScRsp (398 CNHHAPIMKPM): 1 = retcode, 13 = avatar_id (HNOHHOEPFHC). */
    public static byte[] encodeSetAvatarPathScRsp(int retcode, int pathId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            if (pathId > 0) out.writeEnum(13, pathId);
        });
    }

    /** AvatarPathChangedNotify (397 EBGAANBOBAH): 3 = changed_avatar_type (AJJHGEEDLEH), 6 = base_avatar_id (OPCJCDKMJEI). */
    public static byte[] encodeAvatarPathChangedNotify(int baseAvatarId, int changedAvatarType) {
        return encode(out -> {
            if (changedAvatarType > 0) out.writeEnum(3, changedAvatarType);
            if (baseAvatarId > 0) out.writeUInt32(6, baseAvatarId);
        });
    }

    // ==================== 4. DressAvatarSkin / TakeOffAvatarSkin (345/385/365/319) ====================

    public record DressSkinReq(int avatarId, int skinId) {}

    /** DressAvatarSkinCsReq (345): 1 = skin_id (LPIEBCJHOBG), 6 = avatar_id. */
    public static DressSkinReq parseDressAvatarSkinCsReq(byte[] data) throws IOException {
        int avatarId = 0, skinId = 0;
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            for (int tag; (tag = in.readTag()) != 0;) {
                int f = tag >>> 3, wt = tag & 7;
                if (f == 1 && wt == 0) skinId = in.readUInt32();
                else if (f == 6 && wt == 0) avatarId = in.readUInt32();
                else if (!in.skipField(tag)) break;
            }
        }
        return new DressSkinReq(avatarId, skinId);
    }

    /** DressAvatarSkinScRsp (385): 6 = retcode. */
    public static byte[] encodeDressAvatarSkinScRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(6, retcode); });
    }

    /** TakeOffAvatarSkinCsReq (365): 13 = avatar_id. */
    public static int parseTakeOffAvatarSkinCsReq(byte[] data) throws IOException {
        if (data == null || data.length == 0) return 0;
        var in = ProtoSource.newInstance(data);
        for (int tag; (tag = in.readTag()) != 0;) {
            if ((tag >>> 3) == 13 && (tag & 7) == 0) return in.readUInt32();
            if (!in.skipField(tag)) break;
        }
        return 0;
    }

    /** TakeOffAvatarSkinScRsp (319): 11 = retcode. */
    public static byte[] encodeTakeOffAvatarSkinScRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(11, retcode); });
    }

    // ==================== 5. SceneCastSkillCostMp (1412 / 1469) ====================

    public record CastSkillCostMpReq(int attackedGroupId, int skillIndex, int casterId) {}

    /** SceneCastSkillCostMpCsReq (1412): 5 = attacked_group_id (KILNLIBFEFL), 7 = skill_index, 10 = caster_id. */
    public static CastSkillCostMpReq parseSceneCastSkillCostMpCsReq(byte[] data) throws IOException {
        int groupId = 0, skillIndex = 0, casterId = 0;
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            for (int tag; (tag = in.readTag()) != 0;) {
                int f = tag >>> 3, wt = tag & 7;
                if (f == 5 && wt == 0) groupId = in.readUInt32();
                else if (f == 7 && wt == 0) skillIndex = in.readUInt32();
                else if (f == 10 && wt == 0) casterId = in.readUInt32();
                else if (!in.skipField(tag)) break;
            }
        }
        return new CastSkillCostMpReq(groupId, skillIndex, casterId);
    }

    /** SceneCastSkillCostMpScRsp (1469): 1 = retcode, 2 = attacked_group_id (KILNLIBFEFL). */
    public static byte[] encodeSceneCastSkillCostMpScRsp(int retcode, int attackedGroupId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            if (attackedGroupId > 0) out.writeUInt32(2, attackedGroupId);
        });
    }

    /** SceneCastSkillMpUpdateScNotify (1404 BFGACKAFICK): 11 = mp, 14 = attacked_group_id. */
    public static byte[] encodeSceneCastSkillMpUpdateScNotify(int attackedGroupId, int mp) {
        return encode(out -> {
            if (mp > 0) out.writeUInt32(11, mp);
            if (attackedGroupId > 0) out.writeUInt32(14, attackedGroupId);
        });
    }

    // ==================== 6. InteractProp (1496 / 1442) ====================

    public record InteractPropReq(int interactId, int propEntityId, long extra) {}

    /**
     * InteractPropCsReq (1496 OBOAHKMABIJ):
     *   1 = interact_id (PFDCJEDBHHA), 4 = extra (uint64 BNCODJLHDMN), 14 = prop_entity_id (IKCGEKBLABP).
     * Falls back to legacy fields (8 = prop_entity_id, 15 = interact_id) if both 1 and 14 are absent.
     */
    public static InteractPropReq parseInteractPropCsReq(byte[] data) throws IOException {
        int interactId = 0, propEntityId = 0;
        int legacyInteract = 0, legacyEntity = 0;
        long extra = 0L;
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            for (int tag; (tag = in.readTag()) != 0;) {
                int f = tag >>> 3, wt = tag & 7;
                if (f == 1 && wt == 0) interactId = in.readUInt32();
                else if (f == 4 && wt == 0) extra = in.readUInt64();
                else if (f == 14 && wt == 0) propEntityId = in.readUInt32();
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

    /** InteractPropScRsp (1442 LBGHIJGFAFD): 1 = prop_state, 6 = prop_entity_id, 13 = retcode. */
    public static byte[] encodeInteractPropScRsp(int retcode, int propEntityId, int propState) {
        return encode(out -> {
            if (propState > 0) out.writeUInt32(1, propState);
            if (propEntityId > 0) out.writeUInt32(6, propEntityId);
            if (retcode != 0) out.writeUInt32(13, retcode);
        });
    }

    // ==================== 7. Phone Data / Theme / Chat Bubble (5154 / 5142 / 5107) ====================

    /**
     * Exact 4.7.52 GetPhoneDataScRsp (5154 HNPKMPJPIPC), proven from PersonalizeModule._OnGetPhoneDataScRsp (RVA 0x1D0DBF90):
     *   1 = retcode
     *   2 = cur_chat_bubble (CJHEEDBDBFI)
     *   5 = cur_phone_theme (DBDNEGNLNBL)
     *   6 = repeated owned_chat_bubbles (BDKMEAONMNL -> ChatBubbleData.SyncUnlocked)
     *   7 = repeated owned_phone_cases  (CLKCICPABPO -> PhoneCaseDataManager.SyncUnlocked)
     *   9 = cur_phone_case (PDEKPDDNEJF)
     *  15 = repeated owned_phone_themes (IMLCJMEPILI -> PhoneThemeData.SyncUnlocked)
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
            out.writeUInt32(2, curBubble);
            out.writeUInt32(5, curTheme);
            for (int id : bubbles) out.writeUInt32(6, id);
            for (int id : cases) out.writeUInt32(7, id);
            out.writeUInt32(9, finalCase);
            for (int id : themes) out.writeUInt32(15, id);
        });
    }

    /** SelectChatBubbleScRsp (5142 IEIEEEFKLFA): 8 = mk_chat_bubble, 9 = cur_chat_bubble, 10 = retcode. */
    public static byte[] encodeSelectChatBubbleScRsp(int retcode, int mkBubbleId, int curBubbleId) {
        return encode(out -> {
            if (mkBubbleId > 0) out.writeUInt32(8, mkBubbleId);
            if (curBubbleId > 0) out.writeUInt32(9, curBubbleId);
            if (retcode != 0) out.writeUInt32(10, retcode);
        });
    }

    /** SelectPhoneThemeScRsp (5107 PGNEMAJPKND): 5 = retcode, 7 = mk_phone_theme, 12 = cur_phone_theme. */
    public static byte[] encodeSelectPhoneThemeScRsp(int retcode, int mkThemeId, int curThemeId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(5, retcode);
            if (mkThemeId > 0) out.writeUInt32(7, mkThemeId);
            if (curThemeId > 0) out.writeUInt32(12, curThemeId);
        });
    }

    // ==================== 8. Player Outfit Equip (344 / 364) ====================

    public static final int CMD_SET_PLAYER_OUTFIT_CS_REQ = 344; // OJCGDHHEGCJ
    public static final int CMD_SET_PLAYER_OUTFIT_SC_RSP = 364; // CJICCPDKOHF

    /** SetPlayerOutfitCsReq (344 OJCGDHHEGCJ): 3 = CJLCPMDGIBO { 1 = repeated uint32 outfit_id_list }. */
    public static List<Integer> parseSetPlayerOutfitCsReq(byte[] data) throws IOException {
        List<Integer> out = new ArrayList<>();
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            for (int tag; (tag = in.readTag()) != 0;) {
                int f = tag >>> 3, wt = tag & 7;
                if (f == 3 && wt == 2) {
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

    /** SetPlayerOutfitScRsp (364 CJICCPDKOHF): 8 = retcode. */
    public static byte[] encodeSetPlayerOutfitScRsp(int retcode) {
        return encode(out -> { if (retcode != 0) out.writeUInt32(8, retcode); });
    }

    // ==================== 9. UpdatePlayerSetting (92 / 72) & Badges (10114 / 7174) ====================

    public static final int CMD_UPDATE_PLAYER_SETTING_CS_REQ = 92;  // DisplayDiaryReq (KLDMCHLFPDL)
    public static final int CMD_UPDATE_PLAYER_SETTING_SC_RSP = 72;  // UpdatePlayerSettingScRsp (OGPOBJMBBLE)
    public static final int CMD_GET_BADGE_INFO_CS_REQ = 10114;      // GetBadgeInfoCsReq
    public static final int CMD_GET_BADGE_INFO_SC_RSP = 7174;       // GetBadgeInfoScRsp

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

    /** UpdatePlayerSettingScRsp (72): 8 = retcode, 10 = OINGMPMHDKF. */
    public static byte[] encodeUpdatePlayerSettingScRsp(int retcode, byte[] rawSettingBytes) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(8, retcode);
            if (rawSettingBytes != null && rawSettingBytes.length > 0) child(out, 10, rawSettingBytes);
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
     * Exact 4.7.52 GetPlayerDetailInfoScRsp (2942), verified against EGLBADOKDEN.WriteTo & RefreshCollectionData:
     *   5 = PlayerDetailInfo:
     *       2=platform(3=PC), 3=birthday, 4=PlayerRecordInfo(5=books,6=relics/score,8=avatars,9=music,10=EDEGAHHANMF,
     *       11=suWorld,13=avatars,14=lightcones,15=achievements), 5=showDisplayAvatars, 6=nickname, 7=level,
     *       8=chatBubble, 9=rep assist_avatar_list, 10=world_level, 11=signature, 12=is_banned, 13=head_icon,
     *       15=uid, 839=personal_card_id, 857=HeadFrameInfo, 1044=OIIPJFDNPAH, 1047=CJLCPMDGIBO,
     *       1176=rep display_avatar_list, 1541=OHKDPNBGPOA, 1587=gender.
     *   7 = retcode.
     */
    public static byte[] encodeGetPlayerDetailInfoScRsp(Player player) {
        if (player == null) {
            return encode(out -> out.writeUInt32(7, 1));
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
            d.writeEnum(2, 3); // PC
            if (player.getBirthday() > 0) d.writeUInt32(3, player.getBirthday());
            child(d, 4, encode(r -> {
                r.writeUInt32(5, bookCount);
                r.writeUInt32(6, 99999);
                r.writeUInt32(8, finalAvatarCount);
                r.writeUInt32(9, musicCount);
                child(r, 10, encode(c -> {
                    c.writeUInt32(1, 36);
                    c.writeUInt32(2, 12);
                    c.writeUInt32(3, 12);
                    c.writeUInt32(9, 100);
                    c.writeUInt32(11, 100);
                }));
                r.writeUInt32(11, 12);
                r.writeUInt32(13, finalAvatarCount);
                r.writeUInt32(14, finalLcCount);
                r.writeUInt32(15, achievementCount);
            }));
            d.writeBool(5, pa.isDisplayAvatarInfo());
            if (player.getName() != null) d.writeString(6, player.getName());
            d.writeUInt32(7, Math.max(1, player.getLevel()));
            d.writeUInt32(8, chatBubble);
            for (int i = 0; i < assists.size(); i++) {
                var proto = assists.get(i).toDisplayAvatarProto();
                proto.setPos(i);
                child(d, 9, proto.toByteArray());
            }
            d.writeUInt32(10, player.getWorldLevel());
            if (player.getSignature() != null && !player.getSignature().isEmpty()) {
                d.writeString(11, player.getSignature());
            }
            d.writeUInt32(13, player.getHeadIcon());
            d.writeUInt32(15, player.getUid());
            d.writeUInt32(839, personalCard);
            if (finalHeadFrame > 0) {
                child(d, 857, encode(hf -> {
                    hf.writeUInt32(1, finalHeadFrame);
                    hf.writeInt64(2, NativeHeadFrame4752.LEGACY_OWNERSHIP_EXPIRE_TIME);
                }));
            }
            if (outfits != null && !outfits.isEmpty()) {
                child(d, 1047, encode(o -> {
                    for (int oid : outfits) if (oid > 0) o.writeUInt32(1, oid);
                }));
            }
            for (int i = 0; i < displays.size(); i++) {
                var proto = displays.get(i).toDisplayAvatarProto();
                proto.setPos(i);
                child(d, 1176, proto.toByteArray());
            }
            child(d, 1541, encode(s -> {
                if (pa.isDisplayRecordEnabled()) s.writeBool(9, true);
                if (pa.isDisplayCollectionEnabled()) s.writeBool(11, true);
                if (pa.isDisplayOnlineStatusEnabled()) s.writeBool(12, true);
                if (pa.isDisplayDiaryEnabled()) s.writeBool(13, true);
                if (pa.isDisplayHeadFrameEnabled()) s.writeBool(14, true);
            }));
            d.writeUInt32(1587, genderVal);
        });

        return encode(out -> child(out, 5, detail));
    }

    /** Full 4.7.52 GetPlayerDetailInfoScRsp (2942) for the virtual bassaps command bot (UID 99). */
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
            d.writeEnum(2, 3);
            child(d, 4, encode(r -> {
                r.writeUInt32(5, 450);
                r.writeUInt32(6, 99999);
                r.writeUInt32(8, GameData.getAvatarExcelMap().size());
                r.writeUInt32(9, Math.max(120, GameData.getBackGroundMusicExcelMap().size()));
                r.writeUInt32(11, 12);
                r.writeUInt32(13, GameData.getAvatarExcelMap().size());
                r.writeUInt32(14, (int) GameData.getItemExcelMap().values().stream()
                        .filter(emu.lunarcore.data.excel.ItemExcel::isEquipment).count());
                r.writeUInt32(15, 1200);
            }));
            d.writeBool(5, true);
            d.writeString(6, name);
            d.writeUInt32(7, level);
            d.writeUInt32(8, chatBubble);
            if (info != null && info.getDisplayAvatars() != null) {
                for (int i = 0; i < info.getDisplayAvatars().size(); i++) {
                    var av = info.getDisplayAvatars().get(i);
                    int pos = i;
                    child(d, 9, encode(da -> {
                        da.writeUInt32(3, av.getAvatarId());
                        da.writeUInt32(4, 6);
                        da.writeUInt32(12, 6);
                        da.writeUInt32(13, Math.max(1, av.getLevel()));
                        if (pos > 0) da.writeUInt32(15, pos);
                    }));
                }
            }
            d.writeUInt32(10, 6);
            d.writeString(11, sig);
            d.writeUInt32(13, headIcon);
            d.writeUInt32(15, GameConstants.SERVER_CONSOLE_UID);
            d.writeUInt32(839, personalCard);
            if (headFrame > 0) {
                child(d, 857, encode(hf -> {
                    hf.writeUInt32(1, headFrame);
                    hf.writeInt64(2, NativeHeadFrame4752.LEGACY_OWNERSHIP_EXPIRE_TIME);
                }));
            }
            child(d, 1541, encode(s -> {
                s.writeBool(9, true);
                s.writeBool(11, true);
                s.writeBool(12, true);
                s.writeBool(13, true);
                s.writeBool(14, true);
            }));
            d.writeUInt32(1587, 2);
        });

        return encode(out -> child(out, 5, detail));
    }

    // ==================== 11. Exchange Shop BuyGoods (1596 / 1542) ====================

    public record BuyGoodsReq(int goodsId, int interactedPropEntityId, int goodsNum, int[] optionalRewardIds, int itemId, int shopId) {}

    /**
     * Exact 4.7.52 BuyGoodsCsReq (1596 GICAKCOPBBO), proven from ShopModule.<_BuyGoodsAsync>d__2.MoveNext
     * + NetworkManager.NHKNDNODOEM + GICAKCOPBBO.WriteTo (RVA 0x20F2F3A0):
     *   1  = goods_id (DNJCAMKKLPB)
     *   5  = interacted_prop_entity_id (DCABCEOHHNN)
     *   6  = goods_num (PFICEGEEJHE)
     *  10  = repeated uint32 optional_reward_id_list (ALHBEKKLJKK)
     *  11  = item_id (AOLDKFBGNKJ)
     *  14  = shop_id (MCDNNFACGPE)
     */
    public static BuyGoodsReq parseBuyGoodsCsReq(byte[] data) throws IOException {
        int goodsId = 0, propEntityId = 0, goodsNum = 0, itemId = 0, shopId = 0;
        int legacyGoodsNum = 0, legacyItemId = 0, legacyShopId = 0;
        List<Integer> optional = new ArrayList<>();
        if (data != null && data.length > 0) {
            var in = ProtoSource.newInstance(data);
            for (int tag; (tag = in.readTag()) != 0;) {
                int f = tag >>> 3, wt = tag & 7;
                if (f == 1 && wt == 0) goodsId = in.readUInt32();
                else if (f == 5 && wt == 0) propEntityId = in.readUInt32();
                else if (f == 6 && wt == 0) goodsNum = in.readUInt32();
                else if (f == 10) readUIntList(in, wt, optional);
                else if (f == 11 && wt == 0) itemId = in.readUInt32();
                else if (f == 14 && wt == 0) shopId = in.readUInt32();
                else if (f == 8 && wt == 0) legacyGoodsNum = in.readUInt32();
                else if (f == 13 && wt == 0) legacyItemId = in.readUInt32();
                else if (f == 15 && wt == 0) legacyShopId = in.readUInt32();
                else if (!in.skipField(tag)) break;
            }
        }
        // Fallback only for legacy QuickBuf test callers (5=goodsId, 8=goodsNum, 13=itemId, 15=shopId)
        if (shopId == 0 && goodsId == 0 && legacyShopId > 0) {
            shopId = legacyShopId;
            goodsId = propEntityId;
            propEntityId = 0;
            goodsNum = legacyGoodsNum;
            itemId = legacyItemId;
        }
        int[] optArr = optional.stream().mapToInt(Integer::intValue).toArray();
        return new BuyGoodsReq(goodsId, propEntityId, goodsNum, optArr, itemId, shopId);
    }

    /**
     * Exact 4.7.52 BuyGoodsScRsp (1542):
     *   3  = goods_buy_times
     *   4  = retcode
     *   6  = shop_id
     *   8  = goods_id
     *  15  = return_item_list (.ItemList)
     */
    public static byte[] encodeBuyGoodsScRsp(int retcode, int shopId, int goodsId, int goodsBuyTimes, Collection<GameItem> items) {
        return encode(out -> {
            if (goodsBuyTimes > 0) out.writeUInt32(3, goodsBuyTimes);
            if (retcode != 0) out.writeUInt32(4, retcode);
            if (shopId > 0) out.writeUInt32(6, shopId);
            if (goodsId > 0) out.writeUInt32(8, goodsId);
            if (items != null && !items.isEmpty()) {
                child(out, 15, encodeItemList(items));
            }
        });
    }
}
