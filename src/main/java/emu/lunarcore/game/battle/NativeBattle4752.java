package emu.lunarcore.game.battle;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Collection;
import java.util.List;

import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus;
import emu.lunarcore.proto.BattleStatisticsOuterClass.BattleStatistics;
import emu.lunarcore.proto.ItemListOuterClass.ItemList;
import emu.lunarcore.proto.SceneBattleInfoOuterClass.SceneBattleInfo;
import emu.lunarcore.server.packet.BasePacket;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/**
 * Exact 4.7.52 wire codecs for battle lifecycle, sweep, revive-after-rebattle, and Battle College RPCs.
 * Field numbers verified against primary 4.7.52 protocol.pb & commands.json.
 */
public final class NativeBattle4752 {
    public static final int CMD_GET_CUR_BATTLE_INFO_CS_REQ = 160;
    public static final int CMD_GET_CUR_BATTLE_INFO_SC_RSP = 104;
    public static final int CMD_QUIT_BATTLE_CS_REQ = 116;
    public static final int CMD_QUIT_BATTLE_SC_RSP = 188;
    public static final int CMD_ENTER_STAGE_CS_REQ = 42;
    public static final int CMD_ENTER_STAGE_SC_RSP = 12;
    public static final int CMD_SCENE_REVIVE_AFTER_REBATTLE_CS_REQ = 1406;
    public static final int CMD_SCENE_REVIVE_AFTER_REBATTLE_SC_RSP = 1457;
    public static final int CMD_COCOON_SWEEP_CS_REQ = 1303;
    public static final int CMD_COCOON_SWEEP_SC_RSP = 1342;
    public static final int CMD_FARM_ELEMENT_SWEEP_CS_REQ = 1312;
    public static final int CMD_FARM_ELEMENT_SWEEP_SC_RSP = 1374;
    public static final int CMD_GET_BATTLE_COLLEGE_DATA_CS_REQ = 5708;
    public static final int CMD_GET_BATTLE_COLLEGE_DATA_SC_RSP = 5701;
    public static final int CMD_START_BATTLE_COLLEGE_CS_REQ = 5788;
    public static final int CMD_START_BATTLE_COLLEGE_SC_RSP = 5760;

    private NativeBattle4752() {}

    @FunctionalInterface
    private interface Body { void write(ProtoSink out) throws IOException; }

    private static byte[] encode(Body body) {
        var baos = new ByteArrayOutputStream();
        try {
            body.write(ProtoSink.newInstance(baos));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to encode NativeBattle4752 message", e);
        }
        return baos.toByteArray();
    }

    public static BasePacket packet(int cmdId, byte[] body) {
        return new BasePacket(cmdId) {
            { setData(body); }
        };
    }

    public record QuitBattleRequest(int rebattleType, BattleStatistics stt) {}

    public static QuitBattleRequest parseQuitBattle(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int rebattleType = 0;
        BattleStatistics stt = BattleStatistics.newInstance();
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (2 << 3)) rebattleType = in.readEnum();
            else if (tag == ((13 << 3) | 2)) in.readMessage(stt);
            else if (!in.skipField(tag)) break;
        }
        return new QuitBattleRequest(rebattleType, stt);
    }

    public static String parseEnterStageStopDesc(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        String stopDesc = "";
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == ((5 << 3) | 2)) {
                var u = us.hebi.quickbuf.Utf8String.newEmptyInstance();
                in.readString(u);
                stopDesc = u.toString();
            } else if (!in.skipField(tag)) break;
        }
        return stopDesc;
    }

    public static int parseSceneReviveRebattleType(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int rebattleType = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (8 << 3)) rebattleType = in.readEnum();
            else if (!in.skipField(tag)) break;
        }
        return rebattleType;
    }

    public record SweepRequest(int id, int worldLevel) {}

    public static SweepRequest parseCocoonSweep(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int worldLevel = 0, cocoonId = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (7 << 3)) worldLevel = in.readUInt32();
            else if (tag == (12 << 3)) cocoonId = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new SweepRequest(cocoonId, worldLevel);
    }

    public static SweepRequest parseFarmElementSweep(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int farmId = 0, worldLevel = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (1 << 3)) farmId = in.readUInt32();
            else if (tag == (3 << 3)) worldLevel = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return new SweepRequest(farmId, worldLevel);
    }

    public static int parseStartBattleCollegeId(byte[] data) throws IOException {
        var in = ProtoSource.newInstance(data);
        int id = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            if (tag == (2 << 3)) id = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        return id;
    }

    /** GetCurBattleInfoScRsp (133): 3=lastEndStage, 5=battleInfo, 10=lastEndStatus, 11=retcode */
    public static byte[] getCurBattleInfoRsp(int retcode, Battle battle, BattleEndStatus lastEndStatus, int lastEndStageId) {
        return encode(out -> {
            if (lastEndStageId > 0) out.writeUInt32(3, lastEndStageId);
            if (battle != null) {
                SceneBattleInfo info = battle.toProto();
                out.writeMessage(5, info);
            }
            if (lastEndStatus != null && lastEndStatus.getNumber() != 0) {
                out.writeEnum(10, lastEndStatus.getNumber());
            }
            if (retcode != 0) out.writeUInt32(11, retcode);
        });
    }

    /** QuitBattleScRsp (142): 11=retcode */
    public static byte[] quitBattleRsp(int retcode) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(11, retcode);
        });
    }

    /** EnterStageScRsp (8): 2=stopDescEcho, 13=retcode */
    public static byte[] enterStageRsp(int retcode, String stopDesc) {
        return encode(out -> {
            if (stopDesc != null && !stopDesc.isEmpty()) out.writeString(2, stopDesc);
            if (retcode != 0) out.writeUInt32(13, retcode);
        });
    }

    /** SceneReviveAfterRebattleScRsp (1475): 1=retcode */
    public static byte[] sceneReviveAfterRebattleRsp(int retcode) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
        });
    }

    /** CocoonSweepScRsp (1378): 1=retcode, 5=cocoonId, 6=multipleDropCount, 7=multipleDropList, 15=dropList */
    public static byte[] cocoonSweepRsp(int retcode, int cocoonId, int multipleDropCount, List<GameItem> baseDrops, List<GameItem> extraDrops) {
        return encode(out -> {
            if (retcode != 0) out.writeUInt32(1, retcode);
            if (cocoonId > 0) out.writeUInt32(5, cocoonId);
            if (multipleDropCount > 0) out.writeUInt32(6, multipleDropCount);
            if (extraDrops != null && !extraDrops.isEmpty()) out.writeMessage(7, toItemList(extraDrops));
            if (baseDrops != null && !baseDrops.isEmpty()) out.writeMessage(15, toItemList(baseDrops));
        });
    }

    /** FarmElementSweepScRsp (1381): 1=dropList, 6=farmElementId, 13=retcode */
    public static byte[] farmElementSweepRsp(int retcode, int farmElementId, List<GameItem> drops) {
        return encode(out -> {
            if (drops != null && !drops.isEmpty()) out.writeMessage(1, toItemList(drops));
            if (farmElementId > 0) out.writeUInt32(6, farmElementId);
            if (retcode != 0) out.writeUInt32(13, retcode);
        });
    }

    /** GetBattleCollegeDataScRsp (5754): 6=finishedCollegeIds, 12=stamina, 15=retcode */
    public static byte[] getBattleCollegeDataRsp(int retcode, Collection<Integer> finishedIds, int stamina) {
        return encode(out -> {
            if (finishedIds != null) {
                for (int id : finishedIds) out.writeUInt32(6, id);
            }
            if (stamina > 0) out.writeUInt32(12, stamina);
            if (retcode != 0) out.writeUInt32(15, retcode);
        });
    }

    /** StartBattleCollegeScRsp (5773): 8=battleInfo, 9=id, 15=retcode */
    public static byte[] startBattleCollegeRsp(int retcode, int id, Battle battle) {
        return encode(out -> {
            if (battle != null) out.writeMessage(8, battle.toProto());
            if (id > 0) out.writeUInt32(9, id);
            if (retcode != 0) out.writeUInt32(15, retcode);
        });
    }

    private static ItemList toItemList(List<GameItem> items) {
        var list = ItemList.newInstance();
        for (var item : items) {
            list.addItemList(item.toProto());
        }
        return list;
    }
}
