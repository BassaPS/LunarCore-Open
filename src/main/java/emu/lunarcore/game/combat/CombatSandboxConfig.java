package emu.lunarcore.game.combat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Per-player custom sandbox / dummy battle configuration controlled via /sim (/sandbox).
 */
public final class CombatSandboxConfig {
    public static final int DEFAULT_DUMMY_MONSTER_ID = 100204010; // Silvermane Guard (clean melee dummy)
    public static final int DEFAULT_BOSS_MONSTER_ID = 2004010;    // Kafka (clean humanoid boss)
    public static final int DEFAULT_ELITE_MONSTER_ID = 3002010;   // Dreamjolt Troupe's Sweet Gorilla / Beyond Overcooked
    /** Safe FixPoint ceiling (< STANDARD_MAX_INTEGER 1,073,741,823) paired with live auto-refill for true Infinite HP. */
    public static final long INFINITE_HP_POOL = 500_000_000L;
    public static final long MAX_SAFE_HP_OVERRIDE = 900_000_000L;

    /** AttackDamageType bitmask constants matching 4.7.54 C# enum AttackDamageType. */
    public static final int WEAK_PHYSICAL  = 1;
    public static final int WEAK_FIRE      = 2;
    public static final int WEAK_ICE       = 4;
    public static final int WEAK_THUNDER   = 8;
    public static final int WEAK_WIND      = 16;
    public static final int WEAK_QUANTUM   = 32;
    public static final int WEAK_IMAGINARY = 64;
    public static final int WEAK_ALL       = 127;

    public String presetName = "dummy";
    public List<List<Integer>> waves = new ArrayList<>(List.of(new ArrayList<>(List.of(DEFAULT_DUMMY_MONSTER_ID))));
    public int level = 90;
    public int roundsLimit = 5;       // 0 = unlimited
    public boolean infiniteHp = false;// true = 500M pool + live auto-refill (never dies)
    public long hpOverride = 0;       // exact HP if > 0 (clamped <= 900M for FixPoint safety)
    public double hpMultiplier = 1.0; // multiplier if hpOverride == 0
    public double atkMultiplier = 1.0;// 0.0 = 0 ATK passive dummy
    public double defOverride = -1.0; // >= 0 overrides DEF
    public double speedOverride = 0;  // > 0 overrides SPD
    public double toughnessOverride = 0; // > 0 overrides MaxStance
    public int weaknessMask = -1;     // -1 = keep monster default, 0..127 = custom bitmask
    public Map<String, Double> resOverrides = new LinkedHashMap<>(); // "all" or element key -> decimal (e.g. 0.20 = 20%)
    public boolean autoRespawn = true;
    public boolean armed = false;

    public static final Map<String, Integer> PRESET_MONSTERS = Map.ofEntries(
            Map.entry("dummy", 100204010),
            Map.entry("guard", 100204010),
            Map.entry("elite", 3002010),
            Map.entry("boss", 2004010),
            Map.entry("kafka", 2004010),
            Map.entry("cocolia", 1004010),
            Map.entry("svarog", 1014010),
            Map.entry("deer", 2024010),
            Map.entry("hoolay", 2034010),
            Map.entry("argenti", 3024010),
            Map.entry("meme", 3013010),
            Map.entry("nikador", 4014010),
            Map.entry("flame", 4034010),
            Map.entry("zandar", 4044010)
    );

    public CombatSandboxConfig copy() {
        CombatSandboxConfig c = new CombatSandboxConfig();
        c.presetName = this.presetName;
        c.waves = new ArrayList<>();
        for (List<Integer> w : this.waves) c.waves.add(new ArrayList<>(w));
        c.level = this.level;
        c.roundsLimit = this.roundsLimit;
        c.infiniteHp = this.infiniteHp;
        c.hpOverride = this.hpOverride;
        c.hpMultiplier = this.hpMultiplier;
        c.atkMultiplier = this.atkMultiplier;
        c.defOverride = this.defOverride;
        c.speedOverride = this.speedOverride;
        c.toughnessOverride = this.toughnessOverride;
        c.weaknessMask = this.weaknessMask;
        c.resOverrides = new LinkedHashMap<>(this.resOverrides);
        c.autoRespawn = this.autoRespawn;
        c.armed = this.armed;
        return c;
    }

    public int totalEnemyCount() {
        int sum = 0;
        for (List<Integer> w : waves) sum += w.size();
        return sum;
    }

    public String describe() {
        StringBuilder sb = new StringBuilder();
        sb.append("敵:").append(presetName).append(" (");
        for (int i = 0; i < waves.size(); i++) {
            if (i > 0) sb.append(" / ");
            sb.append("W").append(i + 1).append(":").append(waves.get(i).size()).append("体");
        }
        sb.append(") Lv.").append(level);
        sb.append(" | R制限:").append(roundsLimit > 0 ? roundsLimit + "R" : "無制限");
        if (infiniteHp) sb.append(" | HP:∞(無限)");
        else if (hpOverride > 0) sb.append(" | HP:").append(String.format("%,d", hpOverride));
        else if (Math.abs(hpMultiplier - 1.0) > 1e-6) sb.append(" | HPx").append(String.format(Locale.US, "%.2f", hpMultiplier));
        if (Math.abs(atkMultiplier - 1.0) > 1e-6) sb.append(" | ATKx").append(String.format(Locale.US, "%.2f", atkMultiplier));
        if (defOverride >= 0) sb.append(" | DEF:").append((long) defOverride);
        if (speedOverride > 0) sb.append(" | SPD:").append(String.format(Locale.US, "%.1f", speedOverride));
        if (toughnessOverride > 0) sb.append(" | 靭性:").append((long) toughnessOverride);
        if (weaknessMask >= 0) sb.append(" | 弱点:").append(formatWeaknessMask(weaknessMask));
        if (!resOverrides.isEmpty()) {
            sb.append(" | 耐性:");
            int idx = 0;
            for (var e : resOverrides.entrySet()) {
                if (idx++ > 0) sb.append(",");
                sb.append(e.getKey()).append("=").append(Math.round(e.getValue() * 100)).append("%");
            }
        }
        return sb.toString();
    }

    public static int parseWeaknessMask(String raw) {
        if (raw == null || raw.isBlank()) return -1;
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        if (lower.equals("default") || lower.equals("reset")) return -1;
        if (lower.equals("none") || lower.equals("0")) return 0;
        if (lower.equals("all") || lower.equals("全")) return WEAK_ALL;
        int mask = 0;
        for (String tok : lower.split("[,+/|]")) {
            switch (tok.trim()) {
                case "phys", "physical", "物理" -> mask |= WEAK_PHYSICAL;
                case "fire", "炎" -> mask |= WEAK_FIRE;
                case "ice", "氷" -> mask |= WEAK_ICE;
                case "thunder", "lightning", "雷" -> mask |= WEAK_THUNDER;
                case "wind", "風" -> mask |= WEAK_WIND;
                case "quantum", "qua", "量子" -> mask |= WEAK_QUANTUM;
                case "imaginary", "img", "虚数" -> mask |= WEAK_IMAGINARY;
                default -> {}
            }
        }
        return mask;
    }

    public static String formatWeaknessMask(int mask) {
        if (mask < 0) return "標準";
        if (mask == 0) return "なし";
        if (mask == WEAK_ALL) return "全属性";
        List<String> parts = new ArrayList<>();
        if ((mask & WEAK_PHYSICAL) != 0) parts.add("物理");
        if ((mask & WEAK_FIRE) != 0) parts.add("炎");
        if ((mask & WEAK_ICE) != 0) parts.add("氷");
        if ((mask & WEAK_THUNDER) != 0) parts.add("雷");
        if ((mask & WEAK_WIND) != 0) parts.add("風");
        if ((mask & WEAK_QUANTUM) != 0) parts.add("量子");
        if ((mask & WEAK_IMAGINARY) != 0) parts.add("虚数");
        return String.join("/", parts);
    }

    public static String normalizeElementKey(String raw) {
        if (raw == null) return null;
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "all", "全" -> "all";
            case "phys", "physical", "物理" -> "physical";
            case "fire", "炎" -> "fire";
            case "ice", "氷" -> "ice";
            case "thunder", "lightning", "雷" -> "thunder";
            case "wind", "風" -> "wind";
            case "quantum", "qua", "量子" -> "quantum";
            case "imaginary", "img", "虚数" -> "imaginary";
            default -> null;
        };
    }
}
