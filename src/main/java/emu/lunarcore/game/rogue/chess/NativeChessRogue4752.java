package emu.lunarcore.game.rogue.chess;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.ItemListOuterClass.ItemList;
import emu.lunarcore.server.packet.BasePacket;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/**
 * Exact 4.7.52 wire codecs for Simulated Universe: Swarm Disaster (宇宙の蝗害)
 * and Simulated Universe: Gold and Gears (黄金と機械) on the ChessRogue (5400-5599) + RogueModifier (5342) protocol.
 * Every field number verified against primary 4.7.52 protocol.pb & commands.json.
 */
public final class NativeChessRogue4752 {
    public static final int CMD_ROGUE_MODIFIER_SELECT_CELL_CS_REQ = 5388;
    public static final int CMD_ROGUE_MODIFIER_SELECT_CELL_SC_RSP = 5360;

    public static final int CMD_FINISH_SUB_STORY_CS_REQ = 5482;
    public static final int CMD_FINISH_SUB_STORY_SC_RSP = 5441;
    public static final int CMD_GET_NOUS_STORY_INFO_CS_REQ = 5492;
    public static final int CMD_GET_NOUS_STORY_INFO_SC_RSP = 5469;
    public static final int CMD_QUIT_CS_REQ = 5579;
    public static final int CMD_QUIT_SC_RSP = 5480;
    public static final int CMD_START_SC_RSP = 5539;
    public static final int CMD_GET_STORY_AEON_TALK_CS_REQ = 5586;
    public static final int CMD_GET_STORY_AEON_TALK_SC_RSP = 5516;
    public static final int CMD_QUERY_CS_REQ = 5555;
    public static final int CMD_QUERY_SC_RSP = 5531;
    public static final int CMD_CHEAT_ROLL_CS_REQ = 5417;
    public static final int CMD_CHEAT_ROLL_SC_RSP = 5447;
    public static final int CMD_GIVE_UP_CS_REQ = 5403;
    public static final int CMD_GIVE_UP_SC_RSP = 5544;
    public static final int CMD_SELECT_SUB_STORY_CS_REQ = 5569;
    public static final int CMD_SELECT_SUB_STORY_SC_RSP = 5504;
    public static final int CMD_LEAVE_SC_RSP = 5520;
    public static final int CMD_SELECT_CELL_CS_REQ = 5553;
    public static final int CMD_SELECT_CELL_SC_RSP = 5448;
    public static final int CMD_ENTER_AEON_ROOM_SC_RSP = 5451;
    public static final int CMD_ENTER_CELL_CS_REQ = 5583;
    public static final int CMD_ENTER_CELL_SC_RSP = 5501;
    public static final int CMD_ENTER_NEXT_LAYER_SC_RSP = 5449;
    public static final int CMD_NOUS_GET_TALENT_SC_RSP = 5589;
    public static final int CMD_CONFIRM_ROLL_CS_REQ = 5566;
    public static final int CMD_CONFIRM_ROLL_SC_RSP = 5561;
    public static final int CMD_ENTER_SC_RSP = 5411;
    public static final int CMD_NOUS_GET_TALENT_CS_REQ = 5475;
    public static final int CMD_ENTER_AEON_ROOM_CS_REQ = 5536;
    public static final int CMD_ROLL_DICE_CS_REQ = 5483;
    public static final int CMD_ROLL_DICE_SC_RSP = 5513;
    public static final int CMD_ENTER_NEXT_LAYER_CS_REQ = 5412;
    public static final int CMD_GET_STORY_INFO_CS_REQ = 5543;
    public static final int CMD_GET_STORY_INFO_SC_RSP = 5446;
    public static final int CMD_REROLL_DICE_SC_RSP = 5410;
    public static final int CMD_LEAVE_CS_REQ = 5496;
    public static final int CMD_ENTER_CS_REQ = 5481;
    public static final int CMD_REROLL_DICE_CS_REQ = 5557;
    public static final int CMD_NOUS_ENABLE_TALENT_SC_RSP = 5594;
    public static final int CMD_NOUS_START_CS_REQ = 5514;
    public static final int CMD_RESET_DICE_SURFACE_CS_REQ = 5563;
    public static final int CMD_NOUS_EDIT_DICE_SC_RSP = 5453;
    public static final int CMD_SKIP_TEACHING_SC_RSP = 5547;
    public static final int CMD_SKIP_TEACHING_CS_REQ = 5437;
    public static final int CMD_NOUS_ENABLE_TALENT_CS_REQ = 5507;

    private NativeChessRogue4752() {}

    @FunctionalInterface
    private interface Body { void write(ProtoSink out) throws IOException; }

    private static byte[] encode(Body body) {
        var baos = new ByteArrayOutputStream();
        try {
            body.write(ProtoSink.newInstance(baos));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to encode NativeChessRogue4752", e);
        }
        return baos.toByteArray();
    }

    private static void child(ProtoSink out, int field, byte[] body) throws IOException {
        out.writeUInt32NoTag((field << 3) | 2);
        out.writeUInt32NoTag(body.length);
        out.writeRawBytes(body);
    }

    public static BasePacket packet(int cmdId, byte[] body) {
        return new BasePacket(cmdId) {
            { setData(body); }
        };
    }

    // ---- Request Parsers ----

    public record StartRequest(int areaId, int aeonId, int diceBranchId, List<Integer> avatarIds,
                               List<Integer> trialAvatarIds, List<Integer> bannedAeonIds, List<Integer> conundrumIds) {}

    public static StartRequest parseStart(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int areaId = 0, aeonId = 0, branchId = 0;
        List<Integer> banned = new ArrayList<>(), avatars = new ArrayList<>(), trials = new ArrayList<>(), conundrums = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3;
            int wt = tag & 7;
            if (f == 1) readUIntList(in, wt, banned);
            else if (f == 2 && wt == 0) branchId = in.readUInt32();
            else if (f == 5) readUIntList(in, wt, avatars);
            else if (f == 6) readUIntList(in, wt, trials);
            else if (f == 7) readUIntList(in, wt, conundrums);
            else if (f == 8 && wt == 0) areaId = in.readUInt32();
            else if (f == 11 && wt == 0) aeonId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new StartRequest(areaId, aeonId, branchId, avatars, trials, banned, conundrums);
    }

    public static int parseEnterAreaId(byte[] data) throws IOException {
        return readSingleUInt32(data, 7);
    }

    public static int parseSelectCellId(byte[] data) throws IOException {
        return readSingleUInt32(data, 6);
    }

    public record EnterCellRequest(int cellId, int selectCellId) {}

    public static EnterCellRequest parseEnterCell(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int selectId = 0, cellId = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (3 << 3)) selectId = in.readUInt32();
            else if (tag == (11 << 3)) cellId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new EnterCellRequest(cellId, selectId);
    }

    public record CheatRollRequest(int surfaceId, int diceId) {}

    public static CheatRollRequest parseCheatRoll(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int surfaceId = 0, diceId = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (2 << 3)) surfaceId = in.readUInt32();
            else if (tag == (4 << 3)) diceId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new CheatRollRequest(surfaceId, diceId);
    }

    public record EditDiceRequest(int branchId, List<Integer> surfaceIds) {}

    public static EditDiceRequest parseEditDice(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int branchId = 0;
        List<Integer> surfaces = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == ((9 << 3) | 2)) {
                int len = in.readLength();
                int lim = in.pushLimit(len);
                while (!in.isAtEnd()) {
                    int t2 = in.readTag();
                    if (t2 == 0) break;
                    if (t2 == (1 << 3)) branchId = in.readUInt32();
                    else if (t2 == ((5 << 3) | 2)) {
                        int l2 = in.readLength();
                        int lim2 = in.pushLimit(l2);
                        int surf = 0;
                        while (!in.isAtEnd()) {
                            int t3 = in.readTag();
                            if (t3 == 0) break;
                            if (t3 == (11 << 3)) surf = in.readUInt32();
                            else if (!in.skipField(t3)) break;
                        }
                        in.popLimit(lim2);
                        if (surf > 0) surfaces.add(surf);
                    } else if (!in.skipField(t2)) break;
                }
                in.popLimit(lim);
            } else if (!in.skipField(tag)) break;
        }
        return new EditDiceRequest(branchId, surfaces);
    }

    public static int parseEnableTalentId(byte[] data) throws IOException {
        return readSingleUInt32(data, 15);
    }

    public static int parseModifierCellId(byte[] data) throws IOException {
        return readSingleUInt32(data, 10);
    }

    public static int parseAeonTalkStoryId(byte[] data) throws IOException {
        return readSingleUInt32(data, 4);
    }

    public record SubStoryRequest(int subStoryId, int optionId) {}

    public static SubStoryRequest parseSelectSubStory(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int sub = 0, opt = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (2 << 3)) sub = in.readUInt32();
            else if (tag == (8 << 3)) opt = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new SubStoryRequest(sub, opt);
    }

    public static int parseFinishSubStoryId(byte[] data) throws IOException {
        return readSingleUInt32(data, 2);
    }

    private static int readSingleUInt32(byte[] data, int fieldNum) throws IOException {
        var in = ProtoSource.newInstance(data);
        int val = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (fieldNum << 3)) val = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return val;
    }

    private static void readUIntList(ProtoSource in, int wt, List<Integer> out) throws IOException {
        if (wt == 0) {
            out.add(in.readUInt32());
        } else if (wt == 2) {
            int len = in.readLength();
            int lim = in.pushLimit(len);
            while (!in.isAtEnd()) out.add(in.readUInt32());
            in.popLimit(lim);
        }
    }

    // ---- Shared Submessage Encoders ----

    /** HGCIAPKELAF: 1=branchId, 2=status, 5=repeated OCGHBANLLOH(11=surfaceId, 12=slotId), 11=passive */
    private static byte[] encodeDiceBranch(int branchId, List<Integer> faces) {
        return encode(out -> {
            if (branchId > 0) out.writeUInt32(1, branchId);
            if (faces != null) {
                for (int i = 0; i < faces.size(); i++) {
                    int slotId = i + 1;
                    int surf = faces.get(i);
                    child(out, 5, encode(s -> {
                        if (surf > 0) s.writeUInt32(11, surf);
                        s.writeUInt32(12, slotId);
                    }));
                }
            }
        });
    }

    /** MOOKMKEKMKC: 1=repeated HGCIAPKELAF, 14=unlockedSurfaces */
    private static byte[] encodeNousDiceCollection(ChessRogueProgress p) {
        var data = ChessRogueGameData.get();
        return encode(out -> {
            for (var entry : data.nousDiceBranches().values()) {
                List<Integer> faces = p.getCustomDiceFaces().getOrDefault(entry.branchId(), entry.defaultSurfaces());
                child(out, 1, encodeDiceBranch(entry.branchId(), faces));
            }
            for (int surf : data.nousDiceSurfaces()) {
                out.writeUInt32(14, surf);
            }
        });
    }

    /** FDBDLBAPDBE: 9=repeated OKPIPFKONMG(4=talentId, 14=status) */
    private static byte[] encodeTalentList(Collection<Integer> allTalentIds, Collection<Integer> enabledIds) {
        return encode(out -> {
            for (int tid : allTalentIds) {
                int status = enabledIds.contains(tid) ? 3 : 2; // 2=Unlocked/CanEnable, 3=Enabled
                child(out, 9, encode(t -> {
                    t.writeUInt32(4, tid);
                    t.writeEnum(14, status);
                }));
            }
        });
    }

    /** DDAFEPBGOHK: 1=talentPoints, 3=FDBDLBAPDBE */
    private static byte[] encodeTalentContainer(int points, Collection<Integer> allTalentIds, Collection<Integer> enabledIds) {
        return encode(out -> {
            if (points > 0) out.writeUInt32(1, points);
            child(out, 3, encodeTalentList(allTalentIds, enabledIds));
        });
    }

    /** PPAGCEGGCAK (Swarm Disaster QueryInfo): 1=difficulties, 2=dice, 9=clearedAreas, 11=aeonPoints, 14=unlockedAreas, 15=talents */
    public static byte[] encodeSwarmQueryInfo(ChessRogueProgress p) {
        var gd = ChessRogueGameData.get();
        return encode(out -> {
            child(out, 1, encode(d -> {
                for (int cid : p.getUnlockedSwarmAreaIds()) d.writeUInt32(1, cid);
            }));
            child(out, 2, encode(d -> {
                for (int surf : gd.swarmDiceSurfaces()) d.writeUInt32(14, surf);
            }));
            for (int cid : p.getClearedSwarmAreaIds()) out.writeUInt32(9, cid);
            child(out, 11, encode(a -> {
                for (var e : p.getSwarmAeonPoints().entrySet()) {
                    child(a, 6, encode(row -> {
                        row.writeUInt32(6, e.getKey());
                        row.writeUInt32(11, e.getValue());
                    }));
                }
            }));
            for (int uid : p.getUnlockedSwarmAreaIds()) out.writeUInt32(14, uid);
            child(out, 15, encodeTalentContainer(0, gd.swarmTalents().keySet(), p.getEnabledSwarmTalentIds()));
        });
    }

    /** HIMJKAMHLMJ (Gold & Gears / Nous QueryInfo): 2=nousDice, 3=aeon, 9=conundrums, 10=nousTalents, 11=unlockedAreas, 14=clearedAreas */
    public static byte[] encodeNousQueryInfo(ChessRogueProgress p) {
        var gd = ChessRogueGameData.get();
        return encode(out -> {
            child(out, 2, encodeNousDiceCollection(p));
            child(out, 3, encode(a -> {
                for (int aeonId : gd.nousAeons().keySet()) {
                    child(a, 6, encode(row -> {
                        row.writeUInt32(6, aeonId);
                        row.writeUInt32(11, 1);
                    }));
                }
            }));
            child(out, 9, encode(c -> {
                for (int cid : p.getUnlockedNousConundrums()) c.writeUInt32(1, cid);
            }));
            child(out, 10, encodeTalentContainer(p.getNousTalentPoints(), gd.nousTalents().keySet(), p.getEnabledNousTalentIds()));
            for (int uid : p.getUnlockedNousAreaIds()) out.writeUInt32(11, uid);
            for (int cid : p.getClearedNousAreaIds()) out.writeUInt32(14, cid);
        });
    }

    /** KFACLOGFNJF (Active Run Dice Info) */
    public static byte[] encodeRunDiceInfo(ChessRogueProgress.ActiveRun run) {
        return encode(out -> {
            if (run.getDiceBranchId() > 0) out.writeUInt32(1, run.getDiceBranchId());
            if (run.getRerollCount() > 0) out.writeUInt32(6, run.getRerollCount());
            out.writeBool(8, run.getDiceStatus() == 2);
            if (run.getDiceStatus() > 0) out.writeUInt32(9, run.getDiceStatus());
            if (run.getCheatCount() > 0) out.writeUInt32(11, run.getCheatCount());
            if (run.getLastRolledSurfaceId() > 0) out.writeUInt32(14, run.getLastRolledSurfaceId());
            if (run.getPassiveAccumulateValue() > 0) out.writeUInt32(15, run.getPassiveAccumulateValue());
            for (int f : run.getDiceFaces()) out.writeUInt32(26, f);
            if (run.isNous() && run.getDiceBranchId() > 0) {
                child(out, 926, encodeDiceBranch(run.getDiceBranchId(), run.getDiceFaces()));
            }
        });
    }

    /** CGMCMAKMJDK (Single Board Cell): 1=roomId, 2=posX, 4=visited, 5=id, 7=posY, 9=isUnlock, 12=markType(beacon), 15=cellType */
    private static byte[] encodeCell(ChessRogueProgress.BoardCell c) {
        return encode(out -> {
            if (c.getRoomId() > 0) out.writeUInt32(1, c.getRoomId());
            if (c.getPosX() > 0) out.writeUInt32(2, c.getPosX());
            if (c.isVisited()) out.writeBool(4, true);
            out.writeUInt32(5, c.getId());
            if (c.getPosY() > 0) out.writeUInt32(7, c.getPosY());
            if (c.isUnlocked()) out.writeBool(9, true);
            if (c.getBeaconType() > 0) out.writeUInt32(12, c.getBeaconType());
            if (c.getCellType() > 0) out.writeUInt32(15, c.getCellType());
        });
    }

    /** OFGJFLCBBJP (Layer CellList): 7=cells, 12=layerId */
    public static byte[] encodeLayerCells(ChessRogueProgress.ActiveRun run) {
        return encode(out -> {
            for (var c : run.getCells()) child(out, 7, encodeCell(c));
            if (run.getLayerId() > 0) out.writeUInt32(12, run.getLayerId());
        });
    }

    /** LKPCDHCKHKP (Stage & Board Info): 1=areaId, 8=layerId, 9=currentCellId, 10=interferenceLevel, 14=board, 15=countdown */
    private static byte[] encodeStageInfo(ChessRogueProgress.ActiveRun run) {
        return encode(out -> {
            out.writeUInt32(1, run.getAreaId());
            if (run.getLayerId() > 0) out.writeUInt32(8, run.getLayerId());
            if (run.getCurrentCellId() > 0) out.writeUInt32(9, run.getCurrentCellId());
            if (run.getInterferenceLevel() > 0) out.writeUInt32(10, run.getInterferenceLevel());
            child(out, 14, encode(b -> {
                for (var c : run.getCells()) {
                    if (c.isUnlocked() && !c.isVisited()) {
                        child(b, 4, encode(a -> a.writeUInt32(6, c.getId())));
                    }
                }
                if (run.getCurrentCellId() > 0) b.writeUInt32(9, run.getCurrentCellId());
                if (run.getSelectedCellId() > 0) b.writeUInt32(12, run.getSelectedCellId());
                child(b, 15, encode(grid -> {
                    grid.writeUInt32(5, run.getLayerId());
                    grid.writeUInt32(7, Math.max(run.getBoardHeight(), 1));
                    for (var c : run.getCells()) child(grid, 12, encodeCell(c));
                    grid.writeUInt32(14, run.getCurrentCellId());
                    grid.writeUInt32(15, Math.max(run.getBoardWidth(), 1));
                }));
            }));
            out.writeInt32(15, run.getCountdown());
        });
    }

    /** DJEKEGMEHLK (Active Run ChessRogueInfo) */
    public static byte[] encodeActiveRunInfo(ChessRogueProgress.ActiveRun run) {
        return encode(out -> {
            // 1: AEMAPGKPPJA (Nous/Aeon & Cognition value)
            child(out, 1, encode(a -> {
                if (run.getAeonId() > 0) a.writeUInt32(5, run.getAeonId());
                for (int b : run.getBannedAeonIds()) a.writeUInt32(13, b);
                if (run.getCognitionValue() != 0) a.writeInt32(15, run.getCognitionValue());
            }));
            if (run.getAreaId() > 0) out.writeUInt32(2, run.getAreaId());
            // 3: NHLBNBBDHMI (Miracles)
            child(out, 3, encode(m -> child(m, 13, encode(inner -> {
                for (int mid : run.getMiracles()) {
                    child(inner, 11, encode(row -> {
                        row.writeUInt32(3, 1);
                        row.writeUInt32(9, mid);
                        row.writeUInt32(10, 1);
                    }));
                }
            }))));
            // 5: KFACLOGFNJF (Dice)
            child(out, 5, encodeRunDiceInfo(run));
            // 6: MOIOKCDLNHE (Story/SubStory)
            child(out, 6, encode(st -> {
                if (run.getCurrentSubStoryId() > 0) st.writeUInt32(2, run.getCurrentSubStoryId());
            }));
            // 8: EGLAPJGFKPN (Buffs)
            child(out, 8, encode(b -> child(b, 1, encode(inner -> {
                for (var e : run.getBuffs().entrySet()) {
                    child(inner, 15, encode(row -> {
                        row.writeUInt32(3, e.getKey());
                        row.writeUInt32(12, e.getValue());
                    }));
                }
            }))));
            // 10: LKPCDHCKHKP (Stage & Board)
            child(out, 10, encodeStageInfo(run));
            // 13: EPDDOMFGIMK (Cognition / Nous value)
            child(out, 13, encode(nv -> {
                if (run.getCognitionValue() != 0) nv.writeInt32(12, run.getCognitionValue());
            }));
            // 14: KCHPLCFMGLF (Lineup)
            child(out, 14, encode(lu -> {
                for (int aid : run.getLineupAvatarIds()) {
                    child(lu, 10, encode(av -> av.writeUInt32(11, aid)));
                }
            }));
            // 15: AGEOGDOGDMM (Money / Cosmic Fragments)
            child(out, 15, encode(money -> {
                if (run.getFragments() > 0) money.writeUInt32(2, run.getFragments());
            }));
            // 1431: NEGNNJGLFJP (Conundrum Difficulty list: field 5 = KEHKLHMEABI)
            if (!run.getConundrumIds().isEmpty()) {
                child(out, 1431, encode(diff -> {
                    for (int cid : run.getConundrumIds()) diff.writeUInt32(5, cid);
                }));
            }
        });
    }

    /** MANINNKMFHG: 1=SceneInfo, 9=LineupInfo */
    private static byte[] encodeSceneAndLineup(Player player) {
        return encode(out -> {
            if (player.getScene() != null) {
                out.writeMessage(1, player.getScene().toProto());
            }
            if (player.getCurrentLineup() != null) {
                out.writeMessage(9, player.getCurrentLineup().toProto());
            }
        });
    }

    /** OGHPKFMNNHL (Settlement / FinishInfo) */
    private static byte[] encodeFinishInfo(ChessRogueProgress.LastSettlement s, List<GameItem> rewards) {
        return encode(out -> {
            if (s.getDifficulty() > 0) out.writeUInt32(9, s.getDifficulty());
            if (s.isFinished()) out.writeBool(12, true);
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(13, toItemList(rewards));
            if (s.getClearedCells() > 0) out.writeUInt32(14, s.getClearedCells());
            if (s.getTalentPointsEarned() > 0) out.writeUInt32(15, s.getTalentPointsEarned());
            if (s.getScore() > 0) out.writeUInt32(1028, s.getScore());
            if (s.getAreaId() > 0) out.writeUInt32(1928, s.getAreaId());
        });
    }

    // ---- Response Encoders ----

    public static byte[] queryRsp(ChessRogueProgress p) {
        return encode(out -> {
            child(out, 2, encodeSwarmQueryInfo(p));
            if (p.getLastSettlement() != null && (p.getActiveRun() == null || !p.getActiveRun().isActive())) {
                child(out, 3, encodeFinishInfo(p.getLastSettlement(), List.of()));
            }
            child(out, 12, encodeNousQueryInfo(p));
            if (p.getActiveRun() != null && p.getActiveRun().isActive()) {
                child(out, 13, encodeActiveRunInfo(p.getActiveRun()));
            }
        });
    }

    public static byte[] startRsp(int retcode, Player player, ChessRogueProgress.ActiveRun run) {
        return encode(out -> {
            if (run != null) child(out, 8, encodeLayerCells(run));
            if (retcode != 0) out.writeUInt32(12, retcode);
            if (run != null) child(out, 14, encodeActiveRunInfo(run));
            if (retcode == 0) child(out, 15, encodeSceneAndLineup(player));
        });
    }

    public static byte[] enterRsp(int retcode, Player player, ChessRogueProgress.ActiveRun run) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(2, retcode);
            if (retcode == 0) child(out, 4, encodeSceneAndLineup(player));
            if (run != null) {
                out.writeUInt32(6, run.getAreaId());
                child(out, 8, encodeActiveRunInfo(run));
            }
        });
    }

    public static byte[] selectCellRsp(int retcode) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(3, retcode);
        });
    }

    public static byte[] enterCellRsp(int retcode, Player player, ChessRogueProgress.ActiveRun run) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            if (run != null) child(out, 3, encodeActiveRunInfo(run));
            if (retcode == 0) child(out, 6, encodeSceneAndLineup(player));
        });
    }

    public static byte[] rollDiceRsp(int retcode, ChessRogueProgress.ActiveRun run) {
        return encode(out -> {
            if (run != null) child(out, 1, encodeRunDiceInfo(run));
            if (retcode != 0) out.writeUInt32(14, retcode);
        });
    }

    public static byte[] confirmRollRsp(int retcode, ChessRogueProgress.ActiveRun run) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(7, retcode);
            if (run != null) child(out, 9, encodeRunDiceInfo(run));
        });
    }

    public static byte[] rerollDiceRsp(int retcode, ChessRogueProgress.ActiveRun run) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(5, retcode);
            if (run != null) child(out, 15, encodeRunDiceInfo(run));
        });
    }

    public static byte[] cheatRollRsp(int retcode, ChessRogueProgress.ActiveRun run) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(10, retcode);
            if (run != null) child(out, 11, encodeRunDiceInfo(run));
        });
    }

    public static byte[] enterNextLayerRsp(int retcode, Player player, ChessRogueProgress.ActiveRun run) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(2, retcode);
            if (retcode == 0) child(out, 3, encodeSceneAndLineup(player));
            if (run != null) {
                child(out, 7, encodeLayerCells(run));
                child(out, 14, encodeActiveRunInfo(run));
            }
        });
    }

    public static byte[] leaveRsp(int retcode, Player player, ChessRogueProgress p) {
        return encode(out -> {
            if (retcode == 0) child(out, 1, encodeSceneAndLineup(player));
            child(out, 3, encodeNousQueryInfo(p));
            child(out, 6, encodeSwarmQueryInfo(p));
            if (retcode != 0) out.writeUInt32(14, retcode);
        });
    }

    public static byte[] quitRsp(int retcode, Player player, ChessRogueProgress p, List<GameItem> rewards) {
        return encode(out -> {
            if (retcode == 0) child(out, 4, encodeSceneAndLineup(player));
            if (p.getLastSettlement() != null) child(out, 6, encodeFinishInfo(p.getLastSettlement(), rewards));
            child(out, 8, encodeNousQueryInfo(p));
            if (retcode != 0) out.writeUInt32(13, retcode);
            child(out, 15, encodeSwarmQueryInfo(p));
        });
    }

    public static byte[] giveUpRsp(int retcode, Player player, ChessRogueProgress p, List<GameItem> rewards) {
        return encode(out -> {
            if (retcode == 0) child(out, 1, encodeSceneAndLineup(player));
            if (retcode != 0) out.writeUInt32(6, retcode);
            child(out, 9, encodeSwarmQueryInfo(p));
            if (p.getLastSettlement() != null) child(out, 10, encodeFinishInfo(p.getLastSettlement(), rewards));
            child(out, 13, encodeNousQueryInfo(p));
        });
    }

    public static byte[] nousGetTalentRsp(int retcode, ChessRogueProgress p) {
        var gd = ChessRogueGameData.get();
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            child(out, 7, encodeTalentList(gd.nousTalents().keySet(), p.getEnabledNousTalentIds()));
            if (p.getNousTalentPoints() > 0) out.writeUInt32(15, p.getNousTalentPoints());
        });
    }

    public static byte[] nousEnableTalentRsp(int retcode, ChessRogueProgress p) {
        var gd = ChessRogueGameData.get();
        return encode(out -> {
            child(out, 4, encodeTalentList(gd.nousTalents().keySet(), p.getEnabledNousTalentIds()));
            if (retcode != 0) out.writeUInt32(8, retcode);
            if (p.getNousTalentPoints() > 0) out.writeUInt32(14, p.getNousTalentPoints());
        });
    }

    public static byte[] nousEditDiceRsp(int retcode, int branchId, List<Integer> faces) {
        return encode(out -> {
            if (branchId > 0) child(out, 6, encodeDiceBranch(branchId, faces));
            if (retcode != 0) out.writeUInt32(13, retcode);
        });
    }

    public static byte[] modifierSelectCellRsp(int retcode, List<GameItem> rewards) {
        return encode(out -> {
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(1, toItemList(rewards));
            if (retcode != 0) out.writeUInt32(9, retcode);
        });
    }

    public static byte[] enterAeonRoomRsp(int retcode, Player player) {
        return encode(out -> {
            if (retcode == 0) child(out, 3, encodeSceneAndLineup(player));
            if (retcode != 0) out.writeUInt32(4, retcode);
        });
    }

    public static byte[] getStoryInfoRsp(int retcode, ChessRogueProgress p) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(2, retcode);
            for (int sub : p.getFinishedSwarmSubStoryIds()) {
                child(out, 7, encode(e -> {
                    e.writeUInt32(3, sub);
                    e.writeUInt32(4, 1);
                }));
            }
            for (int main : p.getUnlockedSwarmStoryIds()) {
                child(out, 14, encode(e -> {
                    e.writeUInt32(10, main);
                    e.writeUInt32(15, 2);
                }));
            }
        });
    }

    public static byte[] getNousStoryInfoRsp(int retcode, ChessRogueProgress p) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            for (var e : p.getNousMainStoryStatus().entrySet()) {
                child(out, 4, encode(row -> {
                    row.writeEnum(1, e.getValue());
                    row.writeUInt32(3, e.getKey());
                }));
            }
            for (int sub : p.getFinishedNousSubStoryIds()) {
                child(out, 12, encode(row -> row.writeUInt32(14, sub)));
            }
        });
    }

    public static byte[] getStoryAeonTalkRsp(int retcode, int storyId, Map<Integer, Integer> talkMap) {
        return encode(out -> {
            if (talkMap != null) {
                for (var e : talkMap.entrySet()) {
                    child(out, 1, encode(entry -> {
                        entry.writeUInt32(1, e.getKey());
                        entry.writeUInt32(2, e.getValue());
                    }));
                }
            }
            if (retcode != 0) out.writeUInt32(8, retcode);
            if (storyId > 0) out.writeUInt32(11, storyId);
        });
    }

    public static byte[] selectSubStoryRsp(int retcode, int optionId) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(6, retcode);
            if (optionId > 0) out.writeUInt32(13, optionId);
        });
    }

    public static byte[] finishSubStoryRsp(int retcode, int mainStoryId, int subStoryId) {
        return encode(out -> {
            if (mainStoryId > 0) out.writeUInt32(4, mainStoryId);
            if (subStoryId > 0) out.writeUInt32(7, subStoryId);
            if (retcode != 0) out.writeUInt32(15, retcode);
        });
    }

    public static byte[] skipTeachingRsp(int retcode, List<GameItem> rewards) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(3, retcode);
            if (rewards != null && !rewards.isEmpty()) out.writeMessage(4, toItemList(rewards));
        });
    }

    private static ItemList toItemList(List<GameItem> items) {
        var list = ItemList.newInstance();
        for (var i : items) list.addItemList(i.toProto());
        return list;
    }
}
