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
        // 4.8.51 GetChallengeScRsp (1701): retcode=1, challenge_list=7, group_list=9, tierce_ext=12, max_level_list=13
        return message(out -> {
            if (data.hasRetcode()) out.writeUInt32(1, data.getRetcode());
            for (var value : data.getChallengeList()) child(out, 7, challenge(value));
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
            var rewards = new TreeMap<Integer, Long>();
            for (var value : data.getChallengeRewardList())
                rewards.put(value.getGroupId(), value.getTakenChallengeReward());
            var groups = new TreeSet<Integer>();
            if (unlockAll) for (int group : configuredGroups) groups.add(group);
            groups.addAll(rewards.keySet());
            for (int group : groups) child(out, 9, message(p -> {
                p.writeUInt64(5, rewards.getOrDefault(group, 0L));
                p.writeUInt32(9, group);
            }));
            // 4.8.51 field 12 (KKIAFPFKLGE / FMDAAIKLAJA): restores Tierce HasObtainedBadge & HasTakenSpecialReward on login.
            for (int gid : badgeByGroup.keySet()) {
                boolean hasBadge = badgeByGroup.getOrDefault(gid, false);
                boolean hasTaken = specialTakenByGroup.getOrDefault(gid, false);
                child(out, 12, message(p -> {
                    p.writeUInt32(1, gid);
                    if (hasBadge) p.writeBool(2, true);
                    if (hasTaken) p.writeBool(3, true);
                }));
            }
            if (unlockAll) {
                child(out, 13, maxLevel(1, 12, memoryMedal));
                child(out, 13, maxLevel(2, 4, storyMedal));
                child(out, 13, maxLevel(3, 4, bossMedal));
            }
        });
    }

    private static byte[] maxLevel(int type, int level, boolean hasMedal) {
        // 4.8.51 ChallengeHistoryMaxLevel: medal=4, type=7, level=8
        return message(out -> {
            if (hasMedal) out.writeBool(4, true);
            out.writeUInt32(7, type);
            out.writeUInt32(8, level);
        });
    }

    private static byte[] challenge(Challenge data) {
        // 4.8.51 NFLHJCKLPMO: score=1, score_two=3, taken_reward=4, challenge_id=8, stars=10, ext_info=15
        return message(out -> {
            if (data.hasScore()) out.writeUInt32(1, data.getScore());
            if (data.hasScoreTwo()) out.writeUInt32(3, data.getScoreTwo());
            if (data.hasTakenReward()) out.writeUInt32(4, data.getTakenReward());
            if (data.hasChallengeId()) out.writeUInt32(8, data.getChallengeId());
            if (data.hasStars()) out.writeUInt32(10, data.getStars());
            if (data.hasExtInfo()) child(out, 15, stage(data.getExtInfo()));
        });
    }

    public static byte[] encode(GetCurChallengeScRsp data) {
        return encode(data, java.util.List.of());
    }

    public static byte[] encode(GetCurChallengeScRsp data, Iterable<LineupInfo> lineups) {
        // 4.8.51 GetCurChallengeScRsp (1712): cur=3, lineups=9, retcode=15
        return message(out -> {
            if (data.hasChallengeInfo()) child(out, 3, current(data.getChallengeInfo()));
            for (var lineup : lineups) out.writeMessage(9, lineup);
            if (data.hasRetcode()) out.writeUInt32(15, data.getRetcode());
        });
    }

    public static byte[] encode(StartChallengeScRsp data) {
        // 4.8.51 StartChallengeScRsp (1788): retcode=1, lineups=3, scene=4, ext=12, cur=15
        return message(out -> {
            if (data.hasRetcode()) out.writeUInt32(1, data.getRetcode());
            for (var lineup : data.getLineupList()) out.writeMessage(3, lineup);
            if (data.hasScene()) out.writeMessage(4, data.getScene());
            if (data.hasExtInfo()) child(out, 12, stage(data.getExtInfo()));
            if (data.hasChallengeInfo()) child(out, 15, current(data.getChallengeInfo()));
        });
    }

    private static byte[] current(ChallengeInfo data) {
        // 4.8.51 CurChallenge: status=2, rounds=4, score=5, extra_lineup_type=6, score_two=7, ext=11, challenge_id=14
        return message(out -> {
            if (data.hasStatus()) out.writeEnum(2, data.getStatusValue());
            if (data.hasRoundCount()) out.writeUInt32(4, data.getRoundCount());
            if (data.hasScore()) out.writeUInt32(5, data.getScore());
            if (data.hasExtraLineupType()) out.writeEnum(6, data.getExtraLineupTypeValue());
            if (data.hasScoreTwo()) out.writeUInt32(7, data.getScoreTwo());
            if (data.hasExtInfo()) child(out, 11, currentBuffs(data.getExtInfo()));
            if (data.hasChallengeId()) out.writeUInt32(14, data.getChallengeId());
        });
    }

    private static byte[] currentBuffs(ChallengeStoryInfo data) {
        if (data.hasCurStoryBuffs() && data.hasCurBossBuffs())
            throw new IllegalArgumentException("Challenge buff union has both branches");
        // 4.8.51 GGLDCFNHCML: story=6 (BMCLGNGCCEO: buff_list=7), boss=10 (LOGLKPIIOKA: buff_list=7, const=13)
        return message(out -> {
            if (data.hasCurStoryBuffs()) child(out, 6,
                    message(p -> packed(p, 7, data.getCurStoryBuffs().getBuffList())));
            if (data.hasCurBossBuffs()) child(out, 10, message(p -> {
                packed(p, 7, data.getCurBossBuffs().getBuffList());
                p.writeUInt32(13, 1);
            }));
        });
    }

    private static byte[] stage(ChallengeExtInfo data) {
        // 4.8.51 ChallengeStageInfo: boss=14 (EKHHPLNOPCF)
        return message(out -> {
            if (data.hasBossInfo()) child(out, 14, boss(data.getBossInfo()));
        });
    }

    private static byte[] boss(ChallengeBossInfo data) {
        // 4.8.51 EKHHPLNOPCF: flag=2, firstNode=3, secondNode=12, firstLineup=14, secondLineup=15
        return message(out -> {
            out.writeBool(2, true);
            if (data.hasFirstNode()) child(out, 3, bossNode(data.getFirstNode()));
            if (data.hasSecondNode()) child(out, 12, bossNode(data.getSecondNode()));
            for (int id : data.getFirstHalfLineup()) child(out, 14, avatar(id));
            for (int id : data.getSecondHalfLineup()) child(out, 15, avatar(id));
        });
    }

    private static byte[] avatar(int id) {
        // 4.8.51 AvatarLineup: assist=7, type=11, id=12
        return message(out -> out.writeUInt32(12, id));
    }

    private static byte[] bossNode(ChallengeBossSingleNodeInfo data) {
        if (data.hasHasBeenChallenged())
            throw new UnsupportedOperationException("Legacy challenged flag has no proven native semantic alias");
        // 4.8.51 ChallengeBossSingleNodeInfo: is_win=7, buff_id=9, max_score=10
        return message(out -> {
            if (data.hasIsWin()) out.writeBool(7, data.getIsWin());
            if (data.hasBuffId()) out.writeUInt32(9, data.getBuffId());
            if (data.hasMaxScore()) out.writeUInt32(10, data.getMaxScore());
        });
    }

    public static byte[] encode(ChallengeLineupNotify data) {
        // 4.8.51 ChallengeLineupNotify (1774): extra_lineup_type=8
        return message(out -> {
            if (data.hasExtraLineupType()) out.writeEnum(8, data.getExtraLineupTypeValue());
        });
    }

    public static byte[] encode(ChallengeSettleNotify data) {
        if (data.getChallengeIdList().length() != 0 || data.hasChallengeInfo())
            throw new UnsupportedOperationException("Unused legacy settlement extras have no proven alias");
        // 4.8.51 ChallengeSettleNotify (1746): stars=1, score=3, challenge_id=4, reward=5, score_two=9, is_win=11
        return message(out -> {
            if (data.hasStars()) out.writeUInt32(1, data.getStars());
            if (data.hasChallengeScore()) out.writeUInt32(3, data.getChallengeScore());
            if (data.hasChallengeId()) out.writeUInt32(4, data.getChallengeId());
            if (data.hasRewardList()) out.writeMessage(5, data.getRewardList());
            if (data.hasScoreTwo()) out.writeUInt32(9, data.getScoreTwo());
            if (data.hasIsWin()) out.writeBool(11, data.getIsWin());
        });
    }

    public static byte[] encode(TakeChallengeRewardScRsp data) {
        return encode(data, null);
    }

    public static byte[] encode(TakeChallengeRewardScRsp data, emu.lunarcore.proto.ItemListOuterClass.ItemList tierceReward) {
        // 4.8.51 TakeChallengeRewardScRsp (1775): retcode=2, group_id=6, tierce_reward=7, taken_list=15 (EPAPEBOFJJA: reward=8, star=14)
        return message(out -> {
            if (data.hasRetcode()) out.writeUInt32(2, data.getRetcode());
            if (data.hasGroupId()) out.writeUInt32(6, data.getGroupId());
            if (tierceReward != null) out.writeMessage(7, tierceReward);
            for (var reward : data.getTakenRewardList()) child(out, 15, message(p -> {
                if (reward.hasRewardList()) p.writeMessage(8, reward.getRewardList());
                if (reward.hasStarCount()) p.writeUInt32(14, reward.getStarCount());
            }));
        });
    }

    public static byte[] encode(GetChallengeGroupStatisticsScRsp data) {
        return encode(data, ChallengeType.MEMORY);
    }

    public static byte[] encode(GetChallengeGroupStatisticsScRsp data, ChallengeType type) {
        if (data.hasRecord1())
            throw new UnsupportedOperationException("Legacy statistics record has no verified native union mapping");
        // 4.8.51 GetChallengeGroupStatisticsScRsp (1721): group_id=3, retcode=6, memory/story/boss = 7/2/4
        int statisticsField = switch (type) {
            case MEMORY -> 7;
            case STORY -> 2;
            case BOSS -> 4;
        };
        return message(out -> {
            child(out, statisticsField, new byte[0]);
            if (data.hasGroupId()) out.writeUInt32(3, data.getGroupId());
            if (data.hasRetcode()) out.writeUInt32(6, data.getRetcode());
        });
    }

    public static byte[] bossPhaseSettlement(ChallengeInstance instance, BattleTargetList targets) {
        // 4.8.51 ChallengeBossPhaseSettleNotify (1757): score1=1, is_win=2, flag3=3, score2=4, targets=6, stars=7, phase=8, mode=9, flag14=14, challenge_id=15
        return message(out -> {
            out.writeUInt32(1, instance.getScoreStage1());
            out.writeBool(2, instance.isWin());
            out.writeBool(3, true);
            out.writeUInt32(4, instance.getScoreStage2());
            if (targets != null) for (var target : targets.getBattleTargetList()) out.writeMessage(6, target);
            out.writeUInt32(7, instance.getStars());
            out.writeUInt32(8, instance.getCurrentStage());
            out.writeUInt32(9, 1);
            out.writeBool(14, instance.getCurrentStage() == 2);
            out.writeUInt32(15, instance.getChallengeId());
        });
    }

    public static byte[] phaseResponse(SceneInfo scene, int retcode, boolean restart) {
        // 4.8.51 RestartChallengePhaseScRsp (1711): retcode=8, scene=13; EnterChallengeNextPhaseScRsp (1706): retcode=9, scene=11
        return message(out -> {
            out.writeUInt32(restart ? 8 : 9, retcode);
            if (scene != null) out.writeMessage(restart ? 13 : 11, scene);
        });
    }

    public static byte[] partialResponse(SceneInfo scene, LineupInfo lineup, ChallengeInfo challenge, int retcode) {
        // 4.8.51 StartPartialChallengeScRsp (1783): scene=5, cur=6, lineup=8, retcode=15
        return message(out -> {
            if (scene != null) out.writeMessage(5, scene);
            if (challenge != null) child(out, 6, current(challenge));
            if (lineup != null) out.writeMessage(8, lineup);
            out.writeUInt32(15, retcode);
        });
    }

    public record StartRequest(int challengeId, RepeatedInt firstLineup, RepeatedInt secondLineup,
            int firstBuff, int secondBuff) { }

    public static StartRequest parseStart(byte[] bytes) throws IOException {
        // 4.8.51 StartChallengeCsReq (1716): first=1, nativeFirst=5, buffs=7, nativeSecond=8, second=11, id=15
        var input = ProtoSource.newInstance(bytes);
        int id = 0, firstBuff = 0, secondBuff = 0;
        var first = RepeatedInt.newEmptyInstance();
        var second = RepeatedInt.newEmptyInstance();
        var nativeFirst = RepeatedInt.newEmptyInstance();
        var nativeSecond = RepeatedInt.newEmptyInstance();
        for (int tag; (tag = input.readTag()) != 0;) {
            switch (tag) {
                case (1 << 3) -> first.add(input.readUInt32());
                case ((1 << 3) | 2) -> readPacked(input, first);
                case ((5 << 3) | 2) -> nativeFirst.add(parseAvatar(block(input)));
                case ((7 << 3) | 2) -> {
                    int[] buffs = parseBuffChoice(block(input));
                    firstBuff = buffs[0]; secondBuff = buffs[1];
                }
                case ((8 << 3) | 2) -> nativeSecond.add(parseAvatar(block(input)));
                case (11 << 3) -> second.add(input.readUInt32());
                case ((11 << 3) | 2) -> readPacked(input, second);
                case (15 << 3) -> id = input.readUInt32();
                default -> skip(input, tag);
            }
        }
        return new StartRequest(id, nativeFirst.length() == 0 ? first : nativeFirst,
                nativeSecond.length() == 0 ? second : nativeSecond, firstBuff, secondBuff);
    }

    private static int parseAvatar(byte[] bytes) throws IOException {
        // 4.8.51 AvatarLineup: id=12
        var input = ProtoSource.newInstance(bytes);
        int id = 0;
        for (int tag; (tag = input.readTag()) != 0;) {
            if (tag == (12 << 3)) id = input.readUInt32();
            else skip(input, tag);
        }
        return id;
    }

    private static int[] parseBuffChoice(byte[] bytes) throws IOException {
        // 4.8.51 HAFBKJFLGFJ: boss=7 (PBJGJDBAICF: first=4, second=11), story=15 (LHLBFIOLAIA: second=8, first=15)
        var input = ProtoSource.newInstance(bytes);
        int[] buffs = {0, 0};
        for (int tag; (tag = input.readTag()) != 0;) {
            if (tag == ((7 << 3) | 2) || tag == ((15 << 3) | 2)) buffs = parseBuffPair(block(input), tag == ((7 << 3) | 2));
            else skip(input, tag);
        }
        return buffs;
    }

    private static int[] parseBuffPair(byte[] bytes, boolean boss) throws IOException {
        var input = ProtoSource.newInstance(bytes);
        int first = 0, second = 0;
        for (int tag; (tag = input.readTag()) != 0;) {
            if (tag == ((boss ? 4 : 15) << 3)) first = input.readUInt32();
            else if (tag == ((boss ? 11 : 8) << 3)) second = input.readUInt32();
            else skip(input, tag);
        }
        return new int[]{first, second};
    }

    public static StartPartialChallengeCsReq parsePartial(byte[] bytes) throws IOException {
        // 4.8.51 PartialChallengeCsReq (1771): buff_id=9, challenge_id=10, is_first_half=14
        var input = ProtoSource.newInstance(bytes);
        var data = StartPartialChallengeCsReq.newInstance();
        for (int tag; (tag = input.readTag()) != 0;) {
            if (tag == (9 << 3)) data.setBuffId(input.readUInt32());
            else if (tag == (10 << 3)) data.setChallengeId(input.readUInt32());
            else if (tag == (14 << 3)) data.setIsFirstHalf(input.readBool());
            else skip(input, tag);
        }
        return data;
    }

    public static int parseGroup(byte[] bytes, boolean statistics) throws IOException {
        // 4.8.51 GetChallengeGroupStatisticsCsReq (1800): group_id=9; TakeChallengeCumulativeRewardCsReq (1754): group_id=2
        var input = ProtoSource.newInstance(bytes);
        int group = 0;
        for (int tag; (tag = input.readTag()) != 0;) {
            if (tag == ((statistics ? 9 : 2) << 3)) group = input.readUInt32();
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
