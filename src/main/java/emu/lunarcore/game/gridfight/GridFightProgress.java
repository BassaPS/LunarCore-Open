package emu.lunarcore.game.gridfight;

import java.util.ArrayList;
import java.util.List;
import dev.morphia.annotations.Entity;

/** Additive board-mode state. An absent old-account document means no earned progress. */
@Entity(useDiscriminator = false)
public final class GridFightProgress {
    public int version = 1;
    public int season;
    public int nextRunId = 1;
    public int highestClearedDivision;
    public int seasonExp;
    /** Earned current rank. Zero retains the legacy highest-cleared-plus-one interpretation. */
    public int currentDivisionId;
    public List<Integer> permanentTalents = new ArrayList<>();
    public List<Integer> seasonTalents = new ArrayList<>();
    public List<Integer> finishedTutorials = new ArrayList<>();
    /** Availability markers requested by the user; independent of earned task/battle/reward history. */
    public List<Integer> userPolicyTutorialStageIds = new ArrayList<>();
    public List<Tutorial> tutorialProgress = new ArrayList<>();
    public List<Integer> claimedWeeklyRewards = new ArrayList<>();
    public int weeklyScore;
    public List<Integer> trackedTraits = new ArrayList<>();
    public List<Integer> trackedEquips = new ArrayList<>();
    public List<Integer> discoveredRoles = new ArrayList<>();
    public List<Integer> discoveredAugments = new ArrayList<>();
    public List<Integer> discoveredPortals = new ArrayList<>();
    public List<Integer> discoveredEquips = new ArrayList<>();
    public List<Integer> discoveredMonsters = new ArrayList<>();
    /** Opaque applied-reference metadata, native8552 fields6/7; unrelated to earned progression/rewards. */
    public String appliedReferenceFirst = "", appliedReferenceSecond = "";
    public Run run;

    @Entity(useDiscriminator = false)
    public static final class Trailblaze {
        public int version, coin, spent, modifierId;
        public int goodsNode=-1, grantChapter;
        public boolean activated, unlocked;
        public List<Integer> goods = new ArrayList<>();
        public java.util.TreeMap<Integer,Integer> bought = new java.util.TreeMap<>();
    }

    @Entity(useDiscriminator = false)
    public static final class Run {
        public int id, season, divisionId, routeId, node, queue = 1, phase;
        public long randomState;
        public boolean overlock, shopLocked, settled, petPalGuardUsed;
        /** Versioned terminal credit receipt; old settled runs never receive reconstructed rewards. */
        public int settlementCreditVersion, settlementExp, settlementDivisionBefore, settlementDivisionAfter;
        public int gold, level, exp, hp, maxHp, nextRoleId = 1, nextEquipmentId = 1;
        public int portal, portalRerolls, battleId, battlesFinished, wins, tutorialTask, portalExpNodes;
        /** Earned route skips, separate from battles/wins. Absent legacy receipts are not reconstructed. */
        public List<SkippedCombat> skippedCombats = new ArrayList<>();
        public int petPalId, petPalEffectId, battleEliteGroup;
        public int battlePlanNode = -1, battleCampId;
        /** Canonical native GridFightDamageSttInfo4752 from an actual completed battle; old runs have no invented stats. */
        public byte[] lastBattleDamage = new byte[0];
        /** Additive forecast snapshot; version0 is an older run which has not acquired a forecast yet. */
        public int forecastVersion, baseEnemyDifficulty;
        /** New runs opt into primary rank/quality difficulty. Zero preserves pre-policy saved runs. */
        public int investmentDifficultyVersion;
        public List<Integer> difficultyExemptInvestments = new ArrayList<>();
        public List<BossForecast> bossForecasts = new ArrayList<>();
        public int freeShopRefreshes;
        /** Forward-only investment receipts. Old runs start counting from their next actual node. */
        public int investmentPolicyVersion;
        public boolean investmentSpentGold;
        public List<InvestmentState> investmentStates = new ArrayList<>();
        public List<InvestmentGrant> pendingInvestmentGrants = new ArrayList<>();
        @dev.morphia.annotations.Transient public transient boolean drainingInvestments;
        @dev.morphia.annotations.Transient public transient boolean deferInvestmentLevels;
        @dev.morphia.annotations.Transient public transient List<GridFightInvestments.Effect> investmentEffects = new ArrayList<>();
        /** Version1 is the explicitly scoped M7H-compatible Spotlight policy; old runs remain version0. */
        public int spotLightPolicyVersion, spotLightReplaceTotal, spotLightReplaceUsed, spotLightFreeTotal, spotLightFreeUsed;
        public List<SpotLight> spotLights = new ArrayList<>();
        public List<Integer> spotLightDoneNodes = new ArrayList<>();
        public SpotLightChoice spotLightChoice;
        public Encounter encounter;
        public List<Integer> portalOffers = new ArrayList<>();
        public List<Integer> choiceOffers = new ArrayList<>();
        public List<Integer> choiceEquipmentIds = new ArrayList<>();
        public List<Integer> investmentRerolls = new ArrayList<>();
        public List<Integer> excludedInvestmentOffers = new ArrayList<>();
        public List<InvestmentChoice> queuedInvestmentChoices = new ArrayList<>();
        public InvestmentResume investmentResume;
        public int investmentSource, investmentMaxRerolls = 1;
        public boolean investmentUpgrade;
        public List<Integer> campIds = new ArrayList<>();
        public List<Integer> investments = new ArrayList<>();
        /** Explicit reward-route activation receipt; old runs retain their original route. */
        public int rewardRouteVersion, rewardRouteStart, rewardRouteGold;
        public Trailblaze trailblaze = new Trailblaze();
        public List<Role> roles = new ArrayList<>();
        public List<Goods> shop = new ArrayList<>();
        public List<Equipment> equipment = new ArrayList<>();
        public List<Wave> battleWaves = new ArrayList<>();
        public List<Orb> orbs = new ArrayList<>();
        public List<Consumable> consumables = new ArrayList<>();
        public List<Forge> forges = new ArrayList<>();
        public List<Integer> recommendedEquipmentIds = new ArrayList<>();
        public List<RoleForge> roleForges = new ArrayList<>();
        public int roleForgeResumePhase;
        /** Concrete battle-only transforms, stable for a retry/reconnect in the same node. */
        public int combatTransformNode = -1;
        public List<CombatTransform> combatTransforms = new ArrayList<>();
        public List<CombatEquipmentTransform> combatEquipmentTransforms = new ArrayList<>();
        public List<CombatEquipmentGrant> combatEquipmentGrants = new ArrayList<>();
        /** Explicit new-run policy. Saved battle receipts never replace owned equipment. */
        public int xianzhouPolicyVersion;
        public int xianzhouBattleNode = -1;
        public List<XianzhouUpgrade> xianzhouUpgrades = new ArrayList<>();
        /** Optional NPC carrier. Old runs never synthesize an NPC from an augment ID. */
        public Npc cameoNpc;
        /** Additive permanent carriers. Legacy investment IDs never synthesize historical NPC grants. */
        public List<Npc> permanentNpcs = new ArrayList<>();
        public List<DiceBinding> diceBindings = new ArrayList<>();
        public List<Integer> summonedProjections = new ArrayList<>();
        public List<Integer> usedHackOptions = new ArrayList<>();
    }

    @Entity(useDiscriminator = false)
    public static final class SpotLight {
        public int id, spotLightId, roleId, roleUniqueId;
        public boolean lost, disabled;
        public int alchemyNodes, refreshCounter;
    }
    @Entity(useDiscriminator = false)
    public static final class SpotLightChoice {
        public int target, rerolls;
        public List<Integer> candidates = new ArrayList<>();
    }

    @Entity(useDiscriminator = false)
    public static final class SkippedCombat {
        public int node, augmentId;
    }

    @Entity(useDiscriminator = false)
    public static final class Npc {
        public int id, npcId, position, augmentId;
        public List<Integer> equipmentIds = new ArrayList<>();
    }

    @Entity(useDiscriminator = false)
    public static final class CombatTransform {
        public int augmentId, roleUniqueId, star, powerBonus;
    }

    @Entity(useDiscriminator = false)
    public static final class CombatEquipmentTransform {
        public int augmentId, roleUniqueId, equipmentUniqueId, originalEquipmentId, equipmentId;
    }

    @Entity(useDiscriminator = false)
    public static final class XianzhouUpgrade {
        public int roleUniqueId, equipmentUniqueId, originalEquipmentId, equipmentId, layer, chance, side;
    }

    @Entity(useDiscriminator = false)
    public static final class CombatEquipmentGrant {
        public int augmentId, roleUniqueId, equipmentUniqueId, equipmentId;
        public List<Integer> wornEquipmentIds = new ArrayList<>();
    }

    @Entity(useDiscriminator = false)
    public static final class RoleForge {
        public int itemId, star, source;
        public List<Integer> choices = new ArrayList<>();
    }

    @Entity(useDiscriminator = false)
    public static final class InvestmentChoice { public int source, rerolls; public String quality; }
    @Entity(useDiscriminator = false)
    public static final class InvestmentResume {
        public int phase, maxRerolls;
        public List<Integer> offers = new ArrayList<>(), equipment = new ArrayList<>(), rerolls = new ArrayList<>(), excluded = new ArrayList<>();
    }
    @Entity(useDiscriminator = false)
    public static final class InvestmentState {
        public int id, nodes, purchases, uses;
        public boolean claimed;
        /** Only a real selection creates a battle-flag receipt; old owners cannot claim historical rewards. */
        public int battleFlagVersion;
        /** Absolute UTC deadline. Zero on legacy receipts means no timer was earned, never a fresh window. */
        public long expiresAtMs;
        /** A reward-node shop sequence is scheduled once, even after interrupted battle recovery. */
        public int autoRefreshNode = -1;
        public long nextRefreshAtMs;
        /** Earned NPC clock, persisted per node. Legacy rows never receive a fresh historical payout. */
        public int owlGoldNode = -1, owlGoldPaid;
        public long owlNextGoldAtMs;
        public int roleId, capital, refreshes;
        /** Chapter-shop receipt; absent legacy state never replays a historical grant. */
        public int lastShopChapter;
        public int preparedShopNode = -1;
        /** Exclusive contract chosen from its saved equipment offer; zero means not chosen yet. */
        public int selectedEquipmentId;
        public List<Integer> purchasedCosts = new ArrayList<>();
        /** Purchased by the one-per-cost promotion; no longer offered by this run's store. */
        public List<Integer> excludedShopRoles = new ArrayList<>();
        /** Earned after acquisition of the strategy; merge/sell never subtracts this history. */
        public List<RoleAcquisition> acquiredRoles = new ArrayList<>();
        public List<Integer> delayedRoleIds = new ArrayList<>();
    }
    @Entity(useDiscriminator = false)
    public static final class RoleAcquisition { public int roleId, count; }
    @Entity(useDiscriminator = false)
    public static final class InvestmentGrant { public int augmentId; public List<InvestmentDrop> drops = new ArrayList<>(); }
    @Entity(useDiscriminator = false)
    public static final class InvestmentDrop { public int type, itemId, num, star, selectionInvestment; public List<Integer> choices = new ArrayList<>(); }
    @Entity(useDiscriminator = false)
    public static final class BossForecast {
        public int chapter, campId, monsterId, star = 1;
    }
    @Entity(useDiscriminator = false)
    public static final class Encounter {
        public String policyId;
        public int node, rerolls, selectedId;
        /** Reward tier modifier captured when these offers were rolled, never reapplied on query. */
        public int rewardUpgrade;
        public boolean rewardGranted;
        public List<EncounterOption> options = new ArrayList<>();
    }
    @Entity(useDiscriminator = false)
    public static final class EncounterOption {
        public int id, encounterId, quality, campId, penaltyRuleId, difficultyAdd;
        public List<Wave> waves = new ArrayList<>();
        public List<EncounterReward> rewards = new ArrayList<>();
    }
    @Entity(useDiscriminator = false)
    public static final class EncounterReward { public int type, itemId, num; public List<Integer> choices = new ArrayList<>(); }
    @Entity(useDiscriminator = false)
    public static final class Consumable { public int id, itemId, count; }
    @Entity(useDiscriminator = false)
    public static final class Forge { public int id, itemId, position, selectionInvestment; public List<Integer> choices = new ArrayList<>(); }

    @Entity(useDiscriminator = false)
    public static final class Role {
        public int id, roleId, star = 1, position;
        public boolean employmentLocked;
        public List<Integer> equipmentIds = new ArrayList<>();
        /** Earned permille bonuses stay with this role after equipment removal; old saves start empty. */
        public java.util.Map<Integer,Integer> permanentPropertyBonuses = new java.util.TreeMap<>();
    }

    @Entity(useDiscriminator = false)
    public static final class Goods {
        public int roleId, star = 1, price;
        public boolean sold;
    }

    @Entity(useDiscriminator = false)
    public static final class DiceBinding {
        public int diceId;
        public List<Integer> equipmentIds = new ArrayList<>();
        public List<DiceRecommendation> recommendations = new ArrayList<>();
    }

    @Entity(useDiscriminator = false)
    public static final class DiceRecommendation {
        public int roleId;
        public boolean front;
        public List<Integer> equipmentIds = new ArrayList<>();
    }
    @Entity(useDiscriminator = false)
    public static final class Equipment {
        public int id, equipmentId, source;
    }

    @Entity(useDiscriminator = false)
    public static final class Tutorial {
        public int season, division, progressId, lastAcknowledgedTask;
    }

    @Entity(useDiscriminator = false)
    public static final class Wave {
        public int id, formationId;
        public List<Monster> monsters = new ArrayList<>();
    }
    @Entity(useDiscriminator = false)
    public static final class Monster {
        public int id, star = 1;
        public List<Integer> orbIds = new ArrayList<>();
    }
    @Entity(useDiscriminator = false)
    public static final class Orb {
        public int id, itemId;
    }
}
