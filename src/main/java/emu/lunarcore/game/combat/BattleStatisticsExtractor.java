package emu.lunarcore.game.combat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import us.hebi.quickbuf.ProtoSource;

/**
 * Exact 4.7.54 protobuf parser for PVEBattleResultCsReq -> BattleStatistics -> AvatarBattleInfo.
 * Reads real engine-reported damage, skill-type damage breakdown, max hits, skill use counts,
 * rounds elapsed, action value (delay cumulate), and battle duration directly from wire bytes.
 */
public final class BattleStatisticsExtractor {
    private BattleStatisticsExtractor() {}

    public record ExtractedAvatarStats(
            int avatarId,
            int level,
            double totalDamage,
            double totalHeal,
            double totalDamageTaken,
            double totalShield,
            double totalBreakDamage,
            Map<String, Double> attackTypeDamage,
            Map<String, Double> attackTypeMaxDamage,
            Map<String, Integer> skillUseCounts
    ) {}

    public record ExtractedBattleStats(
            int totalTurns,
            int roundsElapsed,
            int avatarTurns,
            int monsterTurns,
            double totalActionValue,
            double costTimeSec,
            List<ExtractedAvatarStats> avatars
    ) {}

    public static ExtractedBattleStats extractFromPveBattleResult(byte[] rawPveBattleResult) {
        // 4.8.51 PVEBattleResultCsReq (108): cost_time=3, stt=10
        return extractFromPacketField(rawPveBattleResult, 10, 3);
    }

    /** Extracts BattleStatistics from QuitBattleCsReq (4.8.51 field 14 = stt) so retreating from Infinite-HP tests still records full stats. */
    public static ExtractedBattleStats extractFromQuitBattle(byte[] rawQuitBattleReq) {
        return extractFromPacketField(rawQuitBattleReq, 14, -1);
    }

    private static ExtractedBattleStats extractFromPacketField(byte[] rawBytes, int sttField, int costTimeField) {
        if (rawBytes == null || rawBytes.length == 0) {
            return new ExtractedBattleStats(0, 0, 0, 0, 0, 0, List.of());
        }
        try {
            var in = ProtoSource.newInstance(rawBytes);
            int fallbackCostTime = 0;
            byte[] sttBytes = null;
            for (int tag; (tag = in.readTag()) != 0;) {
                int f = tag >>> 3, wt = tag & 7;
                if (f == sttField && wt == 2) {
                    sttBytes = readLenDelimited(in);
                } else if (costTimeField > 0 && f == costTimeField && wt == 0) {
                    fallbackCostTime = in.readUInt32();
                } else if (!in.skipField(tag)) {
                    break;
                }
            }
            if (sttBytes == null) {
                return new ExtractedBattleStats(0, 0, 0, 0, 0, fallbackCostTime, List.of());
            }
            return parseBattleStatistics(sttBytes, fallbackCostTime);
        } catch (IOException e) {
            return new ExtractedBattleStats(0, 0, 0, 0, 0, 0, List.of());
        }
    }

    public static ExtractedBattleStats parseBattleStatistics(byte[] sttBytes, int fallbackCostTime) throws IOException {
        var in = ProtoSource.newInstance(sttBytes);
        int totalTurns = 0, rounds = 0, avatarTurns = 0, monsterTurns = 0;
        double totalAv = 0.0, costTime = 0.0;
        List<ExtractedAvatarStats> avatars = new ArrayList<>();

        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 1 && wt == 0) totalTurns = in.readUInt32();
            else if (f == 5 && wt == 1) totalAv = in.readDouble();
            else if (f == 6 && wt == 1) costTime = in.readDouble();
            else if (f == 7 && wt == 2) {
                ExtractedAvatarStats av = parseAvatarBattleInfo(readLenDelimited(in));
                if (av.avatarId() > 0) avatars.add(av);
            } else if (f == 9 && wt == 0) rounds = in.readUInt32();
            else if (f == 11 && wt == 0) avatarTurns = in.readUInt32();
            else if (f == 12 && wt == 0) monsterTurns = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        if (costTime <= 0 && fallbackCostTime > 0) {
            costTime = fallbackCostTime;
        }
        return new ExtractedBattleStats(totalTurns, rounds, avatarTurns, monsterTurns, totalAv, costTime, avatars);
    }

    private static ExtractedAvatarStats parseAvatarBattleInfo(byte[] bytes) throws IOException {
        var in = ProtoSource.newInstance(bytes);
        int id = 0, level = 0;
        double totalDmg = 0, totalHeal = 0, totalTaken = 0, totalShield = 0, totalBreak = 0;
        Map<String, Double> atkDmg = new LinkedHashMap<>();
        Map<String, Double> atkMax = new LinkedHashMap<>();
        Map<String, Integer> skillUses = new LinkedHashMap<>();

        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 2 && wt == 0) id = in.readUInt32();
            else if (f == 3 && wt == 0) level = in.readUInt32();
            else if (f == 10 && wt == 1) totalDmg = in.readDouble();
            else if (f == 11 && wt == 1) totalHeal = in.readDouble();
            else if (f == 12 && wt == 1) totalTaken = in.readDouble();
            else if (f == 14 && wt == 1) totalShield = in.readDouble();
            else if (f == 18 && wt == 2) parseAttackDamage(readLenDelimited(in), atkDmg, true);
            else if (f == 19 && wt == 2) {
                // Break damage by attack type (merge into Break category too)
                double[] holder = new double[1];
                parseAttackDamageSum(readLenDelimited(in), holder);
                if (holder[0] > 0) {
                    atkDmg.merge("撃破", holder[0], Double::sum);
                }
            } else if (f == 20 && wt == 2) parseAttackDamage(readLenDelimited(in), atkMax, false);
            else if (f == 21 && wt == 2) parseSkillUse(readLenDelimited(in), skillUses);
            else if (f == 44 && wt == 1) totalBreak = in.readDouble();
            else if (!in.skipField(tag)) break;
        }

        if (totalDmg <= 0 && !atkDmg.isEmpty()) {
            for (double v : atkDmg.values()) totalDmg += v;
        }
        return new ExtractedAvatarStats(id, level, totalDmg, totalHeal, totalTaken, totalShield, totalBreak,
                atkDmg, atkMax, skillUses);
    }

    private static void parseAttackDamage(byte[] bytes, Map<String, Double> dst, boolean accumulate) throws IOException {
        var in = ProtoSource.newInstance(bytes);
        String type = "";
        double dmg = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 1 && wt == 2) type = new String(readLenDelimited(in), StandardCharsets.UTF_8);
            else if (f == 2 && wt == 1) dmg = in.readDouble();
            else if (!in.skipField(tag)) break;
        }
        if (dmg > 0) {
            String label = localizeAttackType(type);
            if (accumulate) dst.merge(label, dmg, Double::sum);
            else dst.merge(label, dmg, Math::max);
        }
    }

    private static void parseAttackDamageSum(byte[] bytes, double[] sum) throws IOException {
        var in = ProtoSource.newInstance(bytes);
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 2 && wt == 1) sum[0] += in.readDouble();
            else if (!in.skipField(tag)) break;
        }
    }

    private static void parseSkillUse(byte[] bytes, Map<String, Integer> dst) throws IOException {
        var in = ProtoSource.newInstance(bytes);
        String type = "";
        int count = 0;
        for (int tag; (tag = in.readTag()) != 0;) {
            int f = tag >>> 3, wt = tag & 7;
            if (f == 2 && wt == 2) type = new String(readLenDelimited(in), StandardCharsets.UTF_8);
            else if (f == 4 && wt == 0) count = in.readUInt32();
            else if (!in.skipField(tag)) break;
        }
        if (count > 0) {
            dst.merge(localizeAttackType(type), count, Integer::sum);
        }
    }

    public static String localizeAttackType(String raw) {
        if (raw == null || raw.isBlank()) return "その他";
        return switch (raw.trim()) {
            case "Normal", "MazeNormal" -> "通常";
            case "BPSkill" -> "スキル";
            case "Ultra" -> "必殺技";
            case "Insert", "Pursued", "Talent" -> "追加攻撃";
            case "DOT" -> "持続";
            case "ElementDamage", "Break" -> "撃破/付加";
            case "Servant" -> "記憶の精霊";
            case "TrueDamage" -> "確定ダメ";
            case "ElationDamage" -> "愉悦";
            case "Maze" -> "秘技";
            default -> raw.trim();
        };
    }

    private static byte[] readLenDelimited(ProtoSource in) throws IOException {
        int len = in.readLength();
        byte[] buf = new byte[len];
        for (int i = 0; i < len; i++) buf[i] = in.readRawByte();
        return buf;
    }
}
