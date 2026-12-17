package emu.lunarcore.game.combat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.morphia.annotations.Entity;

/**
 * Persistent combat analytics & 5-slot team benchmark storage embedded on Player.
 * Lazy-initialized so existing MongoDB player documents require zero migration.
 */
@Entity(useDiscriminator = false)
public class CombatAnalyticsData {
    public static final int MAX_SLOTS = 5;

    public boolean hudEnabled = true;
    public boolean tabletAutoOpen = true;
    public boolean autoChatSummary = true;
    public CombatReport lastReport;
    public Map<Integer, CombatReport> savedSlots = new LinkedHashMap<>();

    public void normalize() {
        if (savedSlots == null) savedSlots = new LinkedHashMap<>();
        if (lastReport != null) lastReport.normalize();
        savedSlots.values().forEach(CombatReport::normalize);
    }

    @Entity(useDiscriminator = false)
    public static class TeamMemberSnapshot {
        public int avatarId;
        public String name = "";
        public int level;
        public int eidolon;
        public int lightConeId;

        public TeamMemberSnapshot() {}
        public TeamMemberSnapshot(int avatarId, String name, int level, int eidolon, int lightConeId) {
            this.avatarId = avatarId;
            this.name = name != null ? name : String.valueOf(avatarId);
            this.level = level;
            this.eidolon = eidolon;
            this.lightConeId = lightConeId;
        }
    }

    @Entity(useDiscriminator = false)
    public static class AvatarDamageRecord {
        public int avatarId;
        public String name = "";
        public int level;
        public int eidolon;
        public double totalDamage;
        public double sharePercent;
        public double dps;
        public double totalBreakDamage;
        public double totalHeal;
        public double totalShield;
        public double totalDamageTaken;
        public Map<String, Double> damageBySkillType = new LinkedHashMap<>();
        public Map<String, Double> maxHitBySkillType = new LinkedHashMap<>();
        public Map<String, Integer> skillUseCounts = new LinkedHashMap<>();

        public void normalize() {
            if (name == null) name = String.valueOf(avatarId);
            if (damageBySkillType == null) damageBySkillType = new LinkedHashMap<>();
            if (maxHitBySkillType == null) maxHitBySkillType = new LinkedHashMap<>();
            if (skillUseCounts == null) skillUseCounts = new LinkedHashMap<>();
        }
    }

    @Entity(useDiscriminator = false)
    public static class RoundDamageRecord {
        public int roundIndex;
        public double roundDamage;
        public double roundAv;
        public Map<Integer, Double> avatarDamages = new LinkedHashMap<>();

        public RoundDamageRecord() {}
        public RoundDamageRecord(int roundIndex, double roundDamage, double roundAv) {
            this.roundIndex = roundIndex;
            this.roundDamage = roundDamage;
            this.roundAv = roundAv;
        }

        public void normalize() {
            if (avatarDamages == null) avatarDamages = new LinkedHashMap<>();
        }
    }

    @Entity(useDiscriminator = false)
    public static class CombatReport {
        public String label = "";
        public long timestampMs;
        public String endStatus = "WIN";
        public String scenarioSummary = "";
        public int stageId;
        public int roundsLimit;
        public int roundsElapsed;
        public int totalTurns;
        public double costTimeSec;
        public double totalActionValue;
        public double totalDamage;
        public double dps;
        public double dpav;
        public double dmgPerRound;
        public List<TeamMemberSnapshot> team = new ArrayList<>();
        public List<AvatarDamageRecord> avatars = new ArrayList<>();
        public List<RoundDamageRecord> rounds = new ArrayList<>();

        public void normalize() {
            if (label == null) label = "";
            if (endStatus == null) endStatus = "WIN";
            if (scenarioSummary == null) scenarioSummary = "";
            if (team == null) team = new ArrayList<>();
            if (avatars == null) avatars = new ArrayList<>();
            avatars.forEach(AvatarDamageRecord::normalize);
            if (rounds == null) rounds = new ArrayList<>();
            rounds.forEach(RoundDamageRecord::normalize);
        }

        public CombatReport deepCopy(String newLabel) {
            CombatReport c = new CombatReport();
            c.label = newLabel != null ? newLabel : this.label;
            c.timestampMs = this.timestampMs;
            c.endStatus = this.endStatus;
            c.scenarioSummary = this.scenarioSummary;
            c.stageId = this.stageId;
            c.roundsLimit = this.roundsLimit;
            c.roundsElapsed = this.roundsElapsed;
            c.totalTurns = this.totalTurns;
            c.costTimeSec = this.costTimeSec;
            c.totalActionValue = this.totalActionValue;
            c.totalDamage = this.totalDamage;
            c.dps = this.dps;
            c.dpav = this.dpav;
            c.dmgPerRound = this.dmgPerRound;
            for (TeamMemberSnapshot t : this.team) {
                c.team.add(new TeamMemberSnapshot(t.avatarId, t.name, t.level, t.eidolon, t.lightConeId));
            }
            for (AvatarDamageRecord a : this.avatars) {
                AvatarDamageRecord ac = new AvatarDamageRecord();
                ac.avatarId = a.avatarId;
                ac.name = a.name;
                ac.level = a.level;
                ac.eidolon = a.eidolon;
                ac.totalDamage = a.totalDamage;
                ac.sharePercent = a.sharePercent;
                ac.dps = a.dps;
                ac.totalBreakDamage = a.totalBreakDamage;
                ac.totalHeal = a.totalHeal;
                ac.totalShield = a.totalShield;
                ac.totalDamageTaken = a.totalDamageTaken;
                ac.damageBySkillType.putAll(a.damageBySkillType);
                ac.maxHitBySkillType.putAll(a.maxHitBySkillType);
                ac.skillUseCounts.putAll(a.skillUseCounts);
                c.avatars.add(ac);
            }
            for (RoundDamageRecord r : this.rounds) {
                RoundDamageRecord rc = new RoundDamageRecord(r.roundIndex, r.roundDamage, r.roundAv);
                rc.avatarDamages.putAll(r.avatarDamages);
                c.rounds.add(rc);
            }
            return c;
        }
    }
}
