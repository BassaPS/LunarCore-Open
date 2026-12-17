package emu.lunarcore.server.packet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.TreeMap;
import java.util.TreeSet;

import emu.lunarcore.proto.ChallengeOuterClass.Challenge;
import emu.lunarcore.proto.ChallengeBossInfoOuterClass.ChallengeBossInfo;
import emu.lunarcore.proto.ChallengeBossSingleNodeInfoOuterClass.ChallengeBossSingleNodeInfo;
import emu.lunarcore.proto.ChallengeExtInfoOuterClass.ChallengeExtInfo;
import emu.lunarcore.proto.ChallengeInfoOuterClass.ChallengeInfo;
import emu.lunarcore.proto.ChallengeStoryInfoOuterClass.ChallengeStoryInfo;
import emu.lunarcore.proto.ChallengeLineupNotifyOuterClass.ChallengeLineupNotify;
import emu.lunarcore.proto.ChallengeSettleNotifyOuterClass.ChallengeSettleNotify;
import emu.lunarcore.proto.GetChallengeScRspOuterClass.GetChallengeScRsp;
import emu.lunarcore.proto.GetCurChallengeScRspOuterClass.GetCurChallengeScRsp;
import emu.lunarcore.proto.GetChallengeGroupStatisticsScRspOuterClass.GetChallengeGroupStatisticsScRsp;
import emu.lunarcore.proto.StartChallengeScRspOuterClass.StartChallengeScRsp;
import emu.lunarcore.proto.TakeChallengeRewardScRspOuterClass.TakeChallengeRewardScRsp;
import emu.lunarcore.proto.StartPartialChallengeCsReqOuterClass.StartPartialChallengeCsReq;
import emu.lunarcore.proto.LineupInfoOuterClass.LineupInfo;
import emu.lunarcore.proto.BattleTargetListOuterClass.BattleTargetList;
import emu.lunarcore.proto.SceneInfoOuterClass.SceneInfo;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.challenge.ChallengeInstance;
import emu.lunarcore.game.challenge.ChallengeType;
import emu.lunarcore.game.challenge.tierce.ChallengeTierceGameData;
import emu.lunarcore.game.player.Player;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;
import us.hebi.quickbuf.RepeatedInt;

/** Finite 4.7.52 challenge boundary. Retained domain DTOs never serialize their old tags.
 * Native descriptor: 706226cbfc71d8b871576223972d8447c37d32483a517f0e9d51ca84e397ecf3.
 * Names and representation changes are proven by pinned March7thHoney 445ac346.
 */
public final class NativeChallenge4752 {
    private NativeChallenge4752() { }

    @FunctionalInterface
    private interface Body { void write(ProtoSink output) throws IOException; }

    private static byte[] message(Body body) {
        var bytes = new ByteArrayOutputStream();
        try { body.write(ProtoSink.newInstance(bytes)); }
        catch (IOException failure) { throw new IllegalStateException("Could not encode native challenge", failure); }
        return bytes.toByteArray();
    }

    private static void child(ProtoSink out, int field, byte[] bytes) throws IOException {
        out.writeUInt32NoTag((field << 3) | 2);
        out.writeUInt32NoTag(bytes.length);
        out.writeRawBytes(bytes);
    }

    private static void packed(ProtoSink out, int field, RepeatedInt values) throws IOException {
        if (values.length() != 0) child(out, field, message(p -> {
            for (int value : values) p.writeUInt32NoTag(value);
        }));
    }

    public static byte[] encode(GetChallengeScRsp data, Iterable<Integer> configuredGroups, boolean unlockAll) {
        return encode(data, configuredGroups, unlockAll, null);
    }

    public static byte[] encode(GetChallengeScRsp data, Iterable<Integer> configuredGroups, boolean unlockAll, Player player) {
        return message(out -> {
            for (var value : data.getChallengeList()) child(out, 1, challenge(value));
            // Compute Tierce medal & special-reward flags per group and per ChallengeGroupType.
            var badgeByGroup = new TreeMap<Integer, Boolean>();
            var specialTakenByGroup = new TreeMap<Integer, Boolean>();
            boolean memoryMedal = false, storyMedal = false, bossMedal = false;
            if (player != null && player.getChallengeTierceProgress() != null) {
                var tierce = player.getChallengeTierceProgress();
                for (var row : ChallengeTierceGameData.rows()) {
                    var pre = GameData.getChallengeExcelMap().get(row.preId);
                    if (pre == null) continue;
                    int gid = pre.getGroupID();
                    var hist = tierce.history(row.id);
                    boolean obtained = hist != null && hist.badgeObtained;
                    var taken = player.getChallengeManager() == null ? null : player.getChallengeManager().getTakenRewards().get(gid);
                    boolean specialTaken = taken != null && taken.hasTakenReward(0);
                    if (obtained || specialTaken) {
                        badgeByGroup.put(gid, badgeByGroup.getOrDefault(gid, false) || obtained);
                        specialTakenByGroup.put(gid, specialTakenByGroup.getOrDefault(gid, false) || specialTaken);
                    }
                    if (obtained) {
                        switch (pre.getType()) {
                            case MEMORY -> memoryMedal = true;
                            case STORY -> storyMedal = true;
                            case BOSS -> bossMedal = true;
                        }
                    }
                }
            }
            // Existing unlockAllChallenges is a display policy, never a completion/reward write.
            // These three display limits are the exact pinned M7H policy for native MoC/PF/AS.
            if (unlockAll) {
                child(out, 3, maxLevel(1, 12, memoryMedal));
                child(out, 3, maxLevel(2, 4, storyMedal));
                child(out, 3, maxLevel(3, 4, bossMedal));
            }
            var rewards = new TreeMap<Integer, Long>();
            for (var value : data.getChallengeRewardList())
                rewards.put(value.getGroupId(), value.getTakenChallengeReward());
            var groups = new TreeSet<Integer>();
            if (unlockAll) for (int group : configuredGroups) groups.add(group);
            groups.addAll(rewards.keySet());
            for (int group : groups) child(out, 10, message(p -> {
                p.writeUInt64(4, rewards.getOrDefault(group, 0L));
                p.writeUInt32(10, group);
            }));
            if (data.hasRetcode()) out.writeUInt32(13, data.getRetcode());
            // Native 4.7.52 field 14 (KKIAFPFKLGE / FMDAAIKLAJA): restores Tierce HasObtainedBadge & HasTakenSpecialReward on login.
            for (int gid : badgeByGroup.keySet()) {
                boolean hasBadge = badgeByGroup.getOrDefault(gid, false);
                boolean hasTaken = specialTakenByGroup.getOrDefault(gid, false);
                child(out, 14, message(p -> {
                    p.writeUInt32(1, gid);
                    if (hasBadge) p.writeBool(2, true);
                    if (hasTaken) p.writeBool(3, true);
                }));
            }
        });
    }

    private static byte[] maxLevel(int type, int level, boolean hasMedal) {
        return message(out -> {
            out.writeUInt32(7, type);
            out.writeUInt32(8, level);
            if (hasMedal) out.writeBool(14, true);
        });
    }

    private static byte[] challenge(Challenge data) {
        return message(out -> {
            if (data.hasChallengeId()) out.writeUInt32(5, data.getChallengeId());
            if (data.hasScoreTwo()) out.writeUInt32(6, data.getScoreTwo());
            if (data.hasTakenReward()) out.writeUInt32(7, data.getTakenReward());
            if (data.hasStars()) out.writeUInt32(8, data.getStars());
            if (data.hasExtInfo()) child(out, 10, stage(data.getExtInfo()));
            if (data.hasScore()) out.writeUInt32(14, data.getScore());
        });
    }

    public static byte[] encode(GetCurChallengeScRsp data) {
        return encode(data, java.util.List.of());
    }

    public static byte[] encode(GetCurChallengeScRsp data, Iterable<LineupInfo> lineups) {
        return message(out -> {
            for (var lineup : lineups) out.writeMessage(8, lineup);
            if (data.hasChallengeInfo()) child(out, 11, current(data.getChallengeInfo()));
            if (data.hasRetcode()) out.writeUInt32(12, data.getRetcode());
        });
    }

    public static byte[] encode(StartChallengeScRsp data) {
        return message(out -> {
            if (data.hasRetcode()) out.writeUInt32(1, data.getRetcode());
            if (data.hasChallengeInfo()) child(out, 2, current(data.getChallengeInfo()));
            // SceneInfo and LineupInfo already use adopted native generated classes.
            if (data.hasScene()) out.writeMessage(5, data.getScene());
            for (var lineup : data.getLineupList()) out.writeMessage(8, lineup);
            if (data.hasExtInfo()) child(out, 14, stage(data.getExtInfo()));
        });
    }

    private static byte[] current(ChallengeInfo data) {
        return message(out -> {
            if (data.hasRoundCount()) out.writeUInt32(1, data.getRoundCount());
            if (data.hasExtInfo()) child(out, 2, currentBuffs(data.getExtInfo()));
            if (data.hasExtraLineupType()) out.writeEnum(6, data.getExtraLineupTypeValue());
            if (data.hasStatus()) out.writeEnum(8, data.getStatusValue());
            if (data.hasScoreTwo()) out.writeUInt32(10, data.getScoreTwo());
            if (data.hasScore()) out.writeUInt32(11, data.getScore());
            if (data.hasChallengeId()) out.writeUInt32(15, data.getChallengeId());
        });
    }

    private static byte[] currentBuffs(ChallengeStoryInfo data) {
        if (data.hasCurStoryBuffs() && data.hasCurBossBuffs())
            throw new IllegalArgumentException("Challenge buff union has both branches");
        return message(out -> {
            if (data.hasCurStoryBuffs()) child(out, 8,
                    message(p -> packed(p, 7, data.getCurStoryBuffs().getBuffList())));
            if (data.hasCurBossBuffs()) child(out, 15, message(p -> {
                packed(p, 3, data.getCurBossBuffs().getBuffList());
                p.writeUInt32(10, 1); // Native ChallengeBossConst, pinned M7H output policy.
            }));
        });
    }

    private static byte[] stage(ChallengeExtInfo data) {
        return message(out -> {
            if (data.hasBossInfo()) child(out, 6, boss(data.getBossInfo()));
        });
    }

    private static byte[] boss(ChallengeBossInfo data) {
        return message(out -> {
            out.writeBool(1, true); // Pinned M7H boss-stage presentation flag.
            for (int id : data.getSecondHalfLineup()) child(out, 2, avatar(id));
            if (data.hasFirstNode()) child(out, 7, bossNode(data.getFirstNode()));
            for (int id : data.getFirstHalfLineup()) child(out, 12, avatar(id));
            if (data.hasSecondNode()) child(out, 13, bossNode(data.getSecondNode()));
        });
    }

    private static byte[] avatar(int id) {
        // Same finite representation as M7H ToStageInfo: AvatarIdentifier with Id only.
        return message(out -> out.writeUInt32(13, id));
    }

    private static byte[] bossNode(ChallengeBossSingleNodeInfo data) {
        if (data.hasHasBeenChallenged())
            throw new UnsupportedOperationException("Legacy challenged flag has no proven native semantic alias");
        return message(out -> {
            if (data.hasMaxScore()) out.writeUInt32(8, data.getMaxScore());
            if (data.hasIsWin()) out.writeBool(13, data.getIsWin());
            if (data.hasBuffId()) out.writeUInt32(14, data.getBuffId());
        });
    }

    public static byte[] encode(ChallengeLineupNotify data) {
        return message(out -> {
            if (data.hasExtraLineupType()) out.writeEnum(10, data.getExtraLineupTypeValue());
        });
    }

    public static byte[] encode(ChallengeSettleNotify data) {
        if (data.getChallengeIdList().length() != 0 || data.hasChallengeInfo())
            throw new UnsupportedOperationException("Unused legacy settlement extras have no proven alias");
        return message(out -> {
            if (data.hasChallengeId()) out.writeUInt32(3, data.getChallengeId());
            if (data.hasStars()) out.writeUInt32(4, data.getStars());
            if (data.hasIsWin()) out.writeBool(7, data.getIsWin());
            if (data.hasChallengeScore()) out.writeUInt32(9, data.getChallengeScore());
            if (data.hasRewardList()) out.writeMessage(10, data.getRewardList());
            if (data.hasScoreTwo()) out.writeUInt32(14, data.getScoreTwo());
        });
    }

    public static byte[] encode(TakeChallengeRewardScRsp data) {
        return encode(data, null);
    }

    public static byte[] encode(TakeChallengeRewardScRsp data, emu.lunarcore.proto.ItemListOuterClass.ItemList tierceReward) {
        return message(out -> {
            for (var reward : data.getTakenRewardList()) child(out, 4, message(p -> {
                if (reward.hasRewardList()) p.writeMessage(7, reward.getRewardList());
                if (reward.hasStarCount()) p.writeUInt32(8, reward.getStarCount());
            }));
            if (data.hasGroupId()) out.writeUInt32(5, data.getGroupId());
            if (tierceReward != null) out.writeMessage(14, tierceReward);
            if (data.hasRetcode()) out.writeUInt32(15, data.getRetcode());
        });
    }

    public static byte[] encode(GetChallengeGroupStatisticsScRsp data) {
        return encode(data, ChallengeType.MEMORY);
    }

    public static byte[] encode(GetChallengeGroupStatisticsScRsp data, ChallengeType type) {
        if (data.hasRecord1())
            throw new UnsupportedOperationException("Legacy statistics record has no verified native union mapping");
        int statisticsField = switch (type) {
            case MEMORY -> 5;
            case STORY -> 1;
            case BOSS -> 3;
        };
        return message(out -> {
            // The native menu needs its mode discriminator even without an earned record.
            // An empty branch reports no statistics; it does not fabricate a completion.
            child(out, statisticsField, new byte[0]);
            if (data.hasRetcode()) out.writeUInt32(4, data.getRetcode());
            if (data.hasGroupId()) out.writeUInt32(8, data.getGroupId());
        });
    }

    public static byte[] bossPhaseSettlement(ChallengeInstance instance, BattleTargetList targets) {
        return message(out -> {
            out.writeBool(1, instance.isWin());
            out.writeBool(2, true);
            out.writeUInt32(3, instance.getStars());
            out.writeUInt32(4, 1);
            out.writeBool(8, instance.getCurrentStage() == 2);
            if (targets != null) for (var target : targets.getBattleTargetList()) out.writeMessage(9, target);
            out.writeUInt32(10, instance.getCurrentStage());
            out.writeUInt32(11, instance.getChallengeId());
            out.writeUInt32(14, instance.getScoreStage1());
            out.writeUInt32(15, instance.getScoreStage2());
        });
    }

    public static byte[] phaseResponse(SceneInfo scene, int retcode, boolean restart) {
        return message(out -> {
            if (scene != null) out.writeMessage(restart ? 1 : 10, scene);
            out.writeUInt32(restart ? 10 : 11, retcode);
        });
    }

    public static byte[] partialResponse(SceneInfo scene, LineupInfo lineup, ChallengeInfo challenge, int retcode) {
        return message(out -> {
            if (scene != null) out.writeMessage(2, scene);
            if (lineup != null) out.writeMessage(7, lineup);
            out.writeUInt32(9, retcode);
            if (challenge != null) child(out, 13, current(challenge));
        });
    }

    public record StartRequest(int challengeId, RepeatedInt firstLineup, RepeatedInt secondLineup,
            int firstBuff, int secondBuff) { }

    public static StartRequest parseStart(byte[] bytes) throws IOException {
        var input = ProtoSource.newInstance(bytes);
        int id = 0, firstBuff = 0, secondBuff = 0;
        var first = RepeatedInt.newEmptyInstance();
        var second = RepeatedInt.newEmptyInstance();
        var nativeFirst = RepeatedInt.newEmptyInstance();
        var nativeSecond = RepeatedInt.newEmptyInstance();
        for (int tag; (tag = input.readTag()) != 0;) {
            switch (tag) {
                case 8 -> first.add(input.readUInt32());
                case 10 -> readPacked(input, first);
                case 40 -> id = input.readUInt32();
                case 58 -> {
                    int[] buffs = parseBuffChoice(block(input));
                    firstBuff = buffs[0]; secondBuff = buffs[1];
                }
                case 74 -> nativeSecond.add(parseAvatar(block(input)));
                case 80 -> second.add(input.readUInt32());
                case 82 -> readPacked(input, second);
                case 114 -> nativeFirst.add(parseAvatar(block(input)));
                default -> skip(input, tag);
            }
        }
        return new StartRequest(id, nativeFirst.length() == 0 ? first : nativeFirst,
                nativeSecond.length() == 0 ? second : nativeSecond, firstBuff, secondBuff);
    }

    private static int parseAvatar(byte[] bytes) throws IOException {
        var input = ProtoSource.newInstance(bytes);
        int id = 0;
        for (int tag; (tag = input.readTag()) != 0;) {
            if (tag == 104) id = input.readUInt32();
            else skip(input, tag);
        }
        return id;
    }

    private static int[] parseBuffChoice(byte[] bytes) throws IOException {
        var input = ProtoSource.newInstance(bytes);
        int[] buffs = {0, 0};
        for (int tag; (tag = input.readTag()) != 0;) {
            if (tag == 34 || tag == 122) buffs = parseBuffPair(block(input), tag == 122);
            else skip(input, tag);
        }
        return buffs;
    }

    private static int[] parseBuffPair(byte[] bytes, boolean boss) throws IOException {
        var input = ProtoSource.newInstance(bytes);
        int first = 0, second = 0;
        for (int tag; (tag = input.readTag()) != 0;) {
            if (tag == (boss ? 88 : 56)) first = input.readUInt32();
            else if (tag == (boss ? 8 : 64)) second = input.readUInt32();
            else skip(input, tag);
        }
        return new int[]{first, second};
    }

    public static StartPartialChallengeCsReq parsePartial(byte[] bytes) throws IOException {
        var input = ProtoSource.newInstance(bytes);
        var data = StartPartialChallengeCsReq.newInstance();
        for (int tag; (tag = input.readTag()) != 0;) {
            if (tag == 8) data.setBuffId(input.readUInt32());
            else if (tag == 40) data.setChallengeId(input.readUInt32());
            else if (tag == 88) data.setIsFirstHalf(input.readBool());
            else skip(input, tag);
        }
        return data;
    }

    public static int parseGroup(byte[] bytes, boolean statistics) throws IOException {
        var input = ProtoSource.newInstance(bytes);
        int group = 0;
        for (int tag; (tag = input.readTag()) != 0;) {
            if (tag == (statistics ? 120 : 88)) group = input.readUInt32();
            else skip(input, tag);
        }
        return group;
    }

    private static byte[] block(ProtoSource input) throws IOException {
        int length = input.readLength();
        if (length < 0 || length > 65536) throw new IOException("Challenge submessage exceeds size limit");
        byte[] bytes = new byte[length];
        input.readRawBytes(bytes, 0, length);
        return bytes;
    }

    private static void readPacked(ProtoSource input, RepeatedInt values) throws IOException {
        var packed = ProtoSource.newInstance(block(input));
        while (!packed.isAtEnd()) values.add(packed.readUInt32());
    }

    private static void skip(ProtoSource input, int tag) throws IOException {
        if (!input.skipField(tag)) throw new IOException("Unexpected challenge end group");
    }
}
