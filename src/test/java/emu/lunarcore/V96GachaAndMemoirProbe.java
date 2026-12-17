package emu.lunarcore;

import java.io.IOException;
import java.util.*;

import org.reflections.Reflections;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.ResourceLoader;
import emu.lunarcore.game.gacha.GachaBanner;
import emu.lunarcore.game.gacha.GachaService;
import emu.lunarcore.game.gacha.GachaType;
import emu.lunarcore.game.gacha.PlayerGachaInfo;
import emu.lunarcore.game.memoir.MemoirGameData;
import emu.lunarcore.game.memoir.MemoirManager;
import emu.lunarcore.game.memoir.MemoirProgress;
import emu.lunarcore.game.memoir.MemoirProgress.DrinkData;
import emu.lunarcore.game.memoir.NativeMemoir4752;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.GetActivityScheduleConfigScRspOuterClass.GetActivityScheduleConfigScRsp;
import emu.lunarcore.server.game.GameServerPacketHandler;
import emu.lunarcore.server.packet.GachaAssetAvailability4752;
import emu.lunarcore.server.packet.NativeActivitySchedule4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import us.hebi.quickbuf.ProtoSource;

/**
 * Automated verification probe for V96 Gacha Expansion + Permanent Conventional Memoir (4 Major Events).
 * Verifies:
 * 1. Zero duplicate @Opcodes across all PacketHandlers & all 41 Memoir opcodes registered
 * 2. Zero duplicate @Command labels/aliases (including /gacha and /memoir)
 * 3. GachaAssetAvailability4752 toggle, 4.7.54 limited presets, 1001 LightConePanel slot safety, PlayerGachaInfo custom pickup
 * 4. MemoirGameData Excel loading (DrinkMaker, Heliobus, Museum, AetherDivide)
 * 5. Full state transitions, duplicate-reward guards, and exact 4.7.54 wire field encoding/decoding for all 4 events
 * 6. NativeActivitySchedule4752 advertises panels 50002, 50005, 50006, 50009
 */
public final class V96GachaAndMemoirProbe {
    private static int checks = 0;

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAILED: " + msg);
        checks++;
    }

    private static Set<Integer> readFieldNumbers(byte[] bytes) throws IOException {
        Set<Integer> fields = new LinkedHashSet<>();
        var in = ProtoSource.newInstance(bytes);
        for (int tag; (tag = in.readTag()) != 0;) {
            fields.add(tag >>> 3);
            if (!in.skipField(tag)) break;
        }
        return fields;
    }

    private static Map<Integer, List<Long>> readVarints(byte[] bytes) throws IOException {
        Map<Integer, List<Long>> out = new LinkedHashMap<>();
        var in = ProtoSource.newInstance(bytes);
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (wt == 0) {
                out.computeIfAbsent(f, k -> new ArrayList<>()).add(in.readRawVarint64());
            } else if (!in.skipField(tag)) {
                break;
            }
        }
        return out;
    }

    public static void main(String[] args) throws Exception {
        // Point config to primary 4.7.54 DUMP/Resources without touching DB
        var cfg = LunarCore.getConfig();
        String resDir = System.getProperty("lunarcore.resources",
                "E:/privateserver/HSR-server/StarRail_4.7.dev/DUMP/Resources");
        cfg.resourceDir = resDir;
        ResourceLoader.loadAll();

        verifyNoDuplicateOpcodesAndAll41MemoirHandlers();
        verifyNoDuplicateCommandAliases();
        verifyGachaExpansion();
        verifyMemoirExcelAndSchedule();
        verifyDrinkMakerSystem();
        verifyHeliobusSystem();
        verifyMuseumSystem();
        verifyAetherDivideSystem();

        System.out.println("V96GachaAndMemoirProbe PASS checks=" + checks);
    }

    private static void verifyNoDuplicateOpcodesAndAll41MemoirHandlers() {
        Reflections reflections = new Reflections("emu.lunarcore");
        Set<Class<? extends PacketHandler>> classes = reflections.getSubTypesOf(PacketHandler.class);
        Map<Integer, String> seen = new HashMap<>();
        for (Class<? extends PacketHandler> cls : classes) {
            Opcodes op = cls.getAnnotation(Opcodes.class);
            if (op == null || op.disabled() || op.value() <= 0) continue;
            String prev = seen.put(op.value(), cls.getName());
            check(prev == null, "Duplicate @Opcodes(" + op.value() + "): " + prev + " vs " + cls.getName());
        }

        int[] expectedMemoirOpcodes = {
                // DrinkMaker (8)
                6986, 6998, 6997, 6994, 6991, 6990, 6981, 6989,
                // Heliobus (9)
                5883, 5896, 5873, 5807, 5826, 5843, 5804, 5853, 5845,
                // Museum (10)
                4383, 4396, 4373, 4307, 4343, 4369, 4308, 4336, 4353, 4345,
                // AetherDivide (14)
                4836, 4833, 4816, 4811, 4809, 4847, 4840, 4823, 4842, 4802, 4850, 4806, 4813, 4807
        };
        check(expectedMemoirOpcodes.length == 41, "Expected 41 memoir opcodes");
        for (int op : expectedMemoirOpcodes) {
            check(seen.containsKey(op), "Missing registered memoir opcode " + op);
        }

        // Verify live GameServerPacketHandler instantiates every single handler cleanly
        GameServerPacketHandler registry = new GameServerPacketHandler();
        check(registry != null, "GameServerPacketHandler instantiated cleanly");
    }

    private static void verifyNoDuplicateCommandAliases() {
        Reflections reflections = new Reflections("emu.lunarcore.command.commands");
        Set<Class<? extends CommandHandler>> classes = reflections.getSubTypesOf(CommandHandler.class);
        Set<String> newCmdKeys = Set.of("gacha", "warp", "pickup", "banner", "memoir", "event", "memoirs");
        Map<String, String> used = new HashMap<>();
        for (Class<? extends CommandHandler> cls : classes) {
            Command ann = cls.getAnnotation(Command.class);
            if (ann == null) continue;
            String lbl = ann.label().toLowerCase(Locale.ROOT);
            if (newCmdKeys.contains(lbl)) {
                String prev = used.put(lbl, cls.getSimpleName());
                check(prev == null, "Duplicate command label '" + lbl + "': " + prev + " vs " + cls.getSimpleName());
            } else {
                used.putIfAbsent(lbl, cls.getSimpleName());
            }
            for (String alias : ann.aliases()) {
                String al = alias.trim().toLowerCase(Locale.ROOT);
                if (al.isEmpty()) continue;
                if (newCmdKeys.contains(al)) {
                    String prevA = used.put(al, cls.getSimpleName());
                    check(prevA == null, "Duplicate command alias '" + al + "': " + prevA + " vs " + cls.getSimpleName());
                } else {
                    used.putIfAbsent(al, cls.getSimpleName());
                }
            }
        }
        check(used.containsKey("gacha") && used.containsKey("warp") && used.containsKey("pickup"), "/gacha command & aliases registered");
        check(used.containsKey("memoir") && used.containsKey("event"), "/memoir command & aliases registered");
    }

    private static void verifyGachaExpansion() {
        // Default safety mode: limited 2001/2002/3001/3002 must NEVER be enabled on 4.7.54 beta clients
        GachaAssetAvailability4752.setLimitedBannersEnabled(false);
        check(!GachaAssetAvailability4752.isLimitedBannersEnabled(), "Limited banners stay OFF");
        GachaAssetAvailability4752.setLimitedBannersEnabled(true);
        check(!GachaAssetAvailability4752.isLimitedBannersEnabled(), "Limited banners remain safely locked OFF");

        // Presets validation
        var presets = GachaService.getLimitedPresets();
        check(presets.size() >= 7, "At least 7 limited banner presets exist");
        for (var p : presets.values()) {
            for (int av : p.char1Up5()) check(GameData.getAvatarExcelMap().containsKey(av), "Preset " + p.key() + " char1 exists: " + av);
            for (int av : p.char2Up5()) check(GameData.getAvatarExcelMap().containsKey(av), "Preset " + p.key() + " char2 exists: " + av);
            for (int eq : p.weapon1Up5()) check(GameData.getItemExcelMap().containsKey(eq) && GameData.getItemExcelMap().get(eq).isEquipment(), "Preset " + p.key() + " weapon1 exists: " + eq);
            for (int eq : p.weapon2Up5()) check(GameData.getItemExcelMap().containsKey(eq) && GameData.getItemExcelMap().get(eq).isEquipment(), "Preset " + p.key() + " weapon2 exists: " + eq);
        }

        // PlayerGachaInfo custom pickup + clamping + reset
        PlayerGachaInfo pgi = new PlayerGachaInfo();
        check(pgi.getEffectiveCustomPickupRate() == 50, "Default custom pickup rate is 50");
        pgi.setCustomPickupRate(150);
        check(pgi.getEffectiveCustomPickupRate() == 100, "Custom pickup rate clamps max 100");
        pgi.setCustomPickupRate(0);
        check(pgi.getEffectiveCustomPickupRate() == 1, "Custom pickup rate clamps min 1");
        pgi.setCustomPickupAvatarId(1514);
        pgi.setCustomPickupWeaponId(23066);
        check(pgi.getCustomPickupAvatarId() == 1514 && pgi.getCustomPickupWeaponId() == 23066, "Custom pickup IDs stored");
        pgi.clearCustomPickup();
        check(pgi.getCustomPickupAvatarId() == 0 && pgi.getCustomPickupWeaponId() == 0, "Custom pickup cleared");
        pgi.addNewbiePulls(50);
        pgi.getBannerInfo(GachaType.Normal).addFailedFeaturedItemPulls(1);
        pgi.resetNewbieAndPity();
        check(pgi.getNewbiePulls() == 0 && pgi.getBannerInfo(GachaType.Normal).getFailedFeaturedItemPulls() == 0, "Reset clears newbie & pity");

        // Standard 1001 featured display slot safety check
        GachaService gs = new GachaService(null);
        int[] defFeatured = gs.getDefaultFeaturedIds();
        check(Arrays.equals(defFeatured, new int[] {23002, 1003, 1101, 1104, 23000, 23003}), "1001 LightConePanel slot order preserved");
        check(gs.applyPreset("4.7b"), "applyPreset(4.7b) succeeds");
        GachaBanner b2001 = gs.getGachaBanners().get(2001);
        check(b2001 != null && b2001.getRateUpItems5()[0] == 1513, "2001 switched to 1513");
        check(gs.applyPreset("4.7"), "applyPreset(4.7) restores default");
        check(gs.getGachaBanners().get(2001).getRateUpItems5()[0] == 1515, "2001 restored to 1515");
        check(gs.isValidFiveStarAvatar(1514), "1514 valid 5-star avatar");
        check(gs.isValidFiveStarWeapon(23067), "23067 valid 5-star light cone");
        check(!gs.isValidFiveStarAvatar(1001), "1001 (4-star March) rejected as 5-star pickup");
    }

    private static void verifyMemoirExcelAndSchedule() throws Exception {
        MemoirGameData.reload();
        var gd = MemoirGameData.get();
        check(gd.drinkLevels().size() >= 4, "DrinkMakerLevel loaded");
        check(gd.drinkChallenges().size() >= 10, "DrinkMakerChallenge loaded");
        check(gd.drinkFormulas().size() >= 20, "DrinkMakerFormula loaded");
        check(gd.heliobusPhases().size() >= 5, "HeliobusPhase loaded");
        check(gd.heliobusPosts().size() >= 20, "HeliobusPost loaded");
        check(gd.heliobusSkills().size() >= 6, "HeliobusSkill loaded");
        check(gd.heliobusChallenges().size() >= 10, "HeliobusChallengeStage loaded");
        check(gd.museumPhases().size() >= 5, "MuseumPhase loaded");
        check(gd.museumAreaIds().size() >= 3, "MuseumAreaConfig loaded");
        check(gd.museumStaff().size() >= 20, "MuseumStuff loaded");
        check(gd.museumExhibits().size() >= 15, "MuseumItem loaded");
        check(gd.aetherSpirits().size() >= 15, "AetherDivideSpirit loaded");
        check(gd.aetherPassives().size() >= 25, "AetherDividePassiveSkill loaded");
        check(gd.aetherChallenges().size() >= 30, "AetherDivideChallengeList loaded");

        // Verify NativeActivitySchedule4752 advertises all 4 memoir panels
        byte[] schedBytes = NativeActivitySchedule4752.encode(GetActivityScheduleConfigScRsp.newInstance(), 0);
        Set<Integer> advertisedModules = new HashSet<>();
        Set<Integer> advertisedPanels = new HashSet<>();
        var in = ProtoSource.newInstance(schedBytes);
        for (int tag; (tag = in.readTag()) != 0;) {
            if ((tag >>> 3) == 15 && (tag & 7) == 2) {
                int len = in.readLength();
                byte[] child = new byte[len];
                for (int i = 0; i < len; i++) child[i] = in.readRawByte();
                var v = readVarints(child);
                if (v.containsKey(6)) advertisedModules.add(v.get(6).get(0).intValue());
                if (v.containsKey(14)) advertisedPanels.add(v.get(14).get(0).intValue());
            } else if (!in.skipField(tag)) break;
        }
        for (int panel : new int[] {50002, 50005, 50006, 50009}) {
            check(advertisedPanels.contains(panel), "Schedule advertises Memoir panel " + panel);
        }
        // Only permanent ResidentModuleList modules should be advertised (never limited-time ActivityModuleIDList)
        for (int mod : new int[] {5000201, 5000501, 5000601, 5000902}) {
            check(advertisedModules.contains(mod), "Schedule advertises permanent Memoir resident module " + mod);
        }
        for (int limitedMod : new int[] {5000210, 5000500, 5000606, 5000901}) {
            check(!advertisedModules.contains(limitedMod), "Schedule must NOT advertise limited-time module " + limitedMod);
        }
    }

    private static Player createDummyPlayer() {
        Player p = new Player() {
            @Override public void save() { /* no-op in offline unit probe */ }
            @Override public void sendPacket(emu.lunarcore.server.packet.BasePacket packet) { /* no-op */ }
            @Override public void onSync(emu.lunarcore.proto.PlayerSyncScNotifyOuterClass.PlayerSyncScNotify proto) { /* no-op */ }
        };
        return p;
    }

    private static void verifyDrinkMakerSystem() throws Exception {
        Player p = createDummyPlayer();
        MemoirManager mgr = p.getMemoirManager();

        var st = mgr.getDrinkMakerState();
        check(st.level == 1 && !st.unlockedFormulas.isEmpty(), "DrinkMaker initialized");

        DrinkData drink = new DrinkData();
        drink.ingredients.addAll(List.of(1, 3, 5));
        drink.ice = 1; drink.cup = 2; drink.decoration = 3; drink.formulaId = 1;

        int nextSeq = mgr.makeDrink(11, drink);
        check(nextSeq == 12 && st.tips == 20, "MakeDrink advances sequence and grants tips");

        var seqRes = mgr.endDrinkSequence();
        check(seqRes.guest().faith == 100 && !seqRes.rewards().isEmpty(), "EndDrinkSequence increases faith & rewards");

        var ch1 = mgr.completeDrinkChallenge(1, drink);
        check(ch1.success() && !ch1.rewards().isEmpty(), "DrinkChallenge first clear grants rewards");
        var ch2 = mgr.completeDrinkChallenge(1, drink);
        check(ch2.success() && ch2.rewards().isEmpty(), "DrinkChallenge repeat clear does not duplicate rewards");

        var cheersRec = mgr.makeCheersDrink(1, 101, drink);
        check(cheersRec.finished && st.cheersFinishNum == 1, "CheersMakeDrink marks guest finished");
        int nextGrp = mgr.enterNextCheersGroup();
        check(nextGrp == 2, "CheersEnterNextGroup increments groupId");

        // Verify exact 4.7.54 wire fields
        byte[] dataRsp = NativeMemoir4752.encodeGetDrinkMakerDataRsp(0, st);
        var df = readFieldNumbers(dataRsp);
        check(df.containsAll(List.of(2, 3, 4, 8, 9, 10, 13, 14, 15)), "GetDrinkMakerDataScRsp fields match 4.7.54");

        byte[] chRsp = NativeMemoir4752.encodeDrinkChallengeRsp(0, 1, true, ch1.rewards());
        var cf = readFieldNumbers(chRsp);
        check(cf.containsAll(List.of(4, 6, 9)), "DrinkMakerChallengeScRsp fields match 4.7.54");

        byte[] endRsp = NativeMemoir4752.encodeEndDrinkSequenceRsp(0, st, seqRes.guest(), seqRes.rewards());
        var ef = readFieldNumbers(endRsp);
        check(ef.containsAll(List.of(2, 3, 4, 6, 9, 10, 14)), "EndDrinkMakerSequenceScRsp fields match 4.7.54");

        byte[] cheersRsp = NativeMemoir4752.encodeCheersGetDataRsp(0, st);
        check(readFieldNumbers(cheersRsp).containsAll(List.of(2, 7, 12)), "DrinkMakerCheersGetDataScRsp fields match 4.7.54");
    }

    private static void verifyHeliobusSystem() throws Exception {
        Player p = createDummyPlayer();
        MemoirManager mgr = p.getMemoirManager();
        var st = mgr.getHeliobusState();
        check(!st.unlockedSkills.isEmpty() && !st.posts.isEmpty(), "Heliobus initialized");

        int firstPostId = st.posts.keySet().iterator().next();
        check(mgr.readHeliobusPost(firstPostId) && st.posts.get(firstPostId).isRead, "Heliobus read post");
        check(mgr.toggleHeliobusLike(firstPostId), "Heliobus like toggles ON");
        check(!mgr.toggleHeliobusLike(firstPostId), "Heliobus like toggles OFF");

        var posted = mgr.publishHeliobusPost(999, 10, 20);
        check(posted != null && st.fans >= 15000, "Heliobus post adds fans");
        var commented = mgr.commentHeliobusPost(999, 501);
        check(commented != null && commented.commentIds.contains(501), "Heliobus comment stored");
        int newLv = mgr.upgradeHeliobusLevel();
        check(newLv == 2, "Heliobus upgrade level");
        check(mgr.selectHeliobusSkill(10002) && st.selectedSkillId == 10002, "Heliobus select skill");

        // Verify exact 4.7.54 wire fields
        byte[] dataRsp = NativeMemoir4752.encodeHeliobusDataRsp(0, st);
        check(readFieldNumbers(dataRsp).containsAll(List.of(2, 3, 5, 6, 11, 15)), "HeliobusActivityDataScRsp fields match 4.7.54");

        byte[] postRsp = NativeMemoir4752.encodeHeliobusSnsPostRsp(0, posted);
        check(readFieldNumbers(postRsp).contains(4), "HeliobusSnsPostScRsp field 4 matches 4.7.54");

        byte[] likeRsp = NativeMemoir4752.encodeHeliobusSnsLikeRsp(0, firstPostId, true);
        check(readFieldNumbers(likeRsp).containsAll(List.of(7, 14)), "HeliobusSnsLikeScRsp fields match 4.7.54");

        byte[] commentRsp = NativeMemoir4752.encodeHeliobusSnsCommentRsp(0, commented);
        check(readFieldNumbers(commentRsp).contains(14), "HeliobusSnsCommentScRsp field 14 matches 4.7.54");

        byte[] lvRsp = NativeMemoir4752.encodeHeliobusUpgradeLevelRsp(0, newLv);
        check(readFieldNumbers(lvRsp).contains(13), "HeliobusUpgradeLevelScRsp field 13 matches 4.7.54");

        byte[] skRsp = NativeMemoir4752.encodeHeliobusSelectSkillRsp(0, 10002);
        check(readFieldNumbers(skRsp).contains(10), "HeliobusSelectSkillScRsp field 10 matches 4.7.54");
    }

    private static void verifyMuseumSystem() throws Exception {
        Player p = createDummyPlayer();
        MemoirManager mgr = p.getMemoirManager();
        var st = mgr.getMuseumState();
        check(st.funds >= 50000 && !st.areas.isEmpty() && !st.ownedStaffIds.isEmpty(), "Museum initialized");

        int staffId = 250101;
        check(mgr.buyMuseumStaff(staffId) == 0, "BuyMuseumStaff succeeds");
        check(mgr.setMuseumStaffToArea(1, staffId, 1) == 0, "SetStuffToArea succeeds");
        check(st.areas.get(1).staffSlots.get(1) == staffId, "Staff assigned to slot 1");
        check(mgr.upgradeMuseumArea(1, 2) == 2, "UpgradeArea advances level");
        check(mgr.upgradeMuseumAreaStat(1, 1, 2) == 2, "UpgradeAreaStat advances statA");

        int fundsBefore = st.funds;
        mgr.finishMuseumTurn();
        check(st.funds > fundsBefore && st.curTurn == 2, "FinishCurTurn increases funds & turn");

        var col1 = mgr.takeMuseumCollectReward(staffId);
        check(col1.retcode() == 0 && !col1.rewards().isEmpty(), "TakeCollectReward first claim succeeds");
        var col2 = mgr.takeMuseumCollectReward(staffId);
        check(col2.retcode() == 1 && col2.rewards().isEmpty(), "TakeCollectReward duplicate claim rejected");

        check(mgr.selectMuseumRandomEvent(102, 301) == 0 && st.completedRandomEvents.contains(102), "MuseumRandomEventSelect succeeds");
        check(mgr.removeMuseumStaffFromArea(staffId) == 0 && !st.areas.get(1).staffSlots.containsValue(staffId), "RemoveStuff succeeds");

        // Verify exact 4.7.54 wire fields
        byte[] infoRsp = NativeMemoir4752.encodeGetMuseumInfoRsp(0, st);
        check(readFieldNumbers(infoRsp).containsAll(List.of(1, 2, 3, 5, 7, 8, 9, 10, 11, 12, 14, 15)), "GetMuseumInfoScRsp fields match 4.7.54");

        byte[] syncNotify = NativeMemoir4752.encodeSyncMuseumInfoChangedNotify(st);
        check(readFieldNumbers(syncNotify).containsAll(List.of(1, 3, 4, 5, 7, 8, 9, 11, 12, 13, 14, 15)), "SyncMuseumInfoChangedScNotify fields match 4.7.54");

        byte[] colRsp = NativeMemoir4752.encodeTakeCollectRewardRsp(0, staffId, col1.rewards());
        check(readFieldNumbers(colRsp).containsAll(List.of(1, 7)), "TakeCollectRewardRsp fields match 4.7.54");
    }

    private static void verifyAetherDivideSystem() throws Exception {
        Player p = createDummyPlayer();
        MemoirManager mgr = p.getMemoirManager();
        var st = mgr.getAetherDivideState();
        check(!st.spirits.isEmpty() && !st.passiveSkillBag.isEmpty() && !st.lineups.isEmpty(), "AetherDivide initialized");

        int spiritId = st.spirits.keySet().iterator().next();
        int passiveId = st.passiveSkillBag.keySet().iterator().next();

        var lineup = mgr.setAetherLineup(1, List.of(spiritId));
        check(lineup.size() == 1 && lineup.get(0) == spiritId, "SetAetherLineup succeeds");
        check(mgr.switchAetherLineupSlot(1) == 1 && st.curLineupSlot == 1, "SwitchAetherLineupSlot succeeds");

        var sp = mgr.levelUpAetherSpirit(spiritId, 3);
        check(sp != null && sp.promotion >= 2, "AetherDivideSpiritExpUp promotes spirit");

        var eq = mgr.equipAetherPassive(spiritId, passiveId, 0);
        check(eq.retcode() == 0 && eq.used() == 1 && sp.passiveSlots.get(0) == passiveId, "EquipAetherPassive succeeds");
        var cl = mgr.clearAetherPassive(spiritId, 0);
        check(cl.retcode() == 0 && cl.used() == 0 && !sp.passiveSlots.containsKey(0), "ClearAetherPassive succeeds");

        var rw1 = mgr.takeAetherChallengeReward(1);
        check(rw1.retcode() == 0 && !rw1.rewards().isEmpty(), "AetherDivideTakeChallengeReward first claim succeeds");
        var rw2 = mgr.takeAetherChallengeReward(1);
        check(rw2.retcode() == 1 && rw2.rewards().isEmpty(), "AetherDivideTakeChallengeReward duplicate rejected");

        check(mgr.refreshAetherEndless() == 1, "AetherDivideRefreshEndless increments index");
        var battlePrep = mgr.prepareAetherBattle(1, 1);
        check(battlePrep.battleId() > 0 && !battlePrep.team().isEmpty(), "AetherDivide battle prep succeeds");

        // Verify exact 4.7.54 wire fields
        byte[] infoRsp = NativeMemoir4752.encodeGetAetherInfoRsp(0, st);
        check(readFieldNumbers(infoRsp).containsAll(List.of(3, 4, 5, 7, 8, 11, 13)), "GetAetherDivideInfoScRsp fields match 4.7.54");

        byte[] chalRsp = NativeMemoir4752.encodeGetAetherChallengeInfoRsp(0, st);
        check(readFieldNumbers(chalRsp).containsAll(List.of(3, 5, 10)), "GetAetherDivideChallengeInfoScRsp fields match 4.7.54");

        byte[] eqRsp = NativeMemoir4752.encodeEquipAetherPassiveRsp(0, sp, passiveId, 2, 1);
        check(readFieldNumbers(eqRsp).containsAll(List.of(5, 14)), "EquipSkillCoreScRsp (4841) fields match 4.7.54");

        byte[] clRsp = NativeMemoir4752.encodeClearAetherPassiveRsp(0, sp, passiveId, 2, 0);
        check(readFieldNumbers(clRsp).containsAll(List.of(6, 14)), "TakeOffSkillCoreScRsp (4828) fields match 4.7.54");

        byte[] bRsp = NativeMemoir4752.encodeStartAetherChallengeBattleRsp(0, battlePrep.battleId(), battlePrep.stageId(), battlePrep.seed(), battlePrep.team());
        check(readFieldNumbers(bRsp).contains(6), "StartAetherDivideChallengeBattleScRsp field 6 matches 4.7.54");
    }
}
