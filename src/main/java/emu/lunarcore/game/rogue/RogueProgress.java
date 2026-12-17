package emu.lunarcore.game.rogue;

import java.util.ArrayList;
import java.util.List;
import dev.morphia.annotations.Entity;
import emu.lunarcore.util.Position;

/** Additive state: old player documents have no run and no invented clears. */
@Entity(useDiscriminator = false)
public final class RogueProgress {
    public int schemaVersion = 1;
    public List<Integer> firstPassedAreas = new ArrayList<>();
    /** Explicit user skip policy, kept distinct from actual terminal-boss victories. */
    public List<Integer> userCompletedTutorialAreas = new ArrayList<>();
    public Run run;
    /** Native virtual item33; old saves start at zero, never synthesized inventory item2802. */
    public int immersionKeys;
    public List<ImmersionExchange> immersionExchanges = new ArrayList<>();
    @Entity(useDiscriminator = false)
    public static final class ImmersionExchange {
        public String connectionId;
        public int packetId, count;
    }
    /** Recoverable immersion journal, including unfinished payments after a run is left. */
    public List<ImmersionClaim> immersionClaims = new ArrayList<>();
    /** Classic Rogue Talent Tree, Aeon progression, Weekly Score & Handbook state (additive, backward compatible). */
    public int abilityPoints, weeklyScore;
    public List<Integer> unlockedTalents = new ArrayList<>();
    public List<Integer> claimedScoreRewards = new ArrayList<>();
    public java.util.Map<Integer, Integer> aeonExp = new java.util.HashMap<>();
    public java.util.Map<Integer, List<Integer>> claimedAeonRewards = new java.util.HashMap<>();
    public List<Integer> finishedAeonDialogues = new ArrayList<>();
    public List<Integer> discoveredBuffs = new ArrayList<>();
    public List<Integer> discoveredMiracles = new ArrayList<>();
    public List<Integer> claimedMiracleHandbookRewards = new ArrayList<>();
    public List<Integer> discoveredEvents = new ArrayList<>();
    public List<Integer> claimedEventHandbookRewards = new ArrayList<>();
    public List<Integer> exhibitionIds = new ArrayList<>();
    public List<Integer> collectionIds = new ArrayList<>();

    @Entity(useDiscriminator = false)
    public static final class ImmersionClaim {
        public String id, runId, connectionId, policyId;
        public int packetId, areaId, siteId, roomId, groupId, instId, entityId;
        public boolean useKey, paid, complete;
        public int staminaCost, trailblazeExp, credits;
        public List<ImmersionRelic> relics = new ArrayList<>();
    }
    @Entity(useDiscriminator = false)
    public static final class ImmersionRelic {
        public String objectId;
        public int itemId, mainAffix, responseUid;
        public List<emu.lunarcore.game.inventory.GameItemSubAffix> subAffixes = new ArrayList<>();
    }

    @Entity(useDiscriminator = false)
    public static final class Run {
        /** Assigned lazily with the first immersion claim, never derived from a map or date. */
        public String immersionId;
        public int areaId, mapId, aeonId, currentSiteId, startSiteId;
        public int status = 1;
        public boolean active = true, win;
        public int coin, actionSeq = 1, pendingDrafts, rerolls, rerollLimit;
        public int savedMp, savedLeader;
        public int returnEntryId;
        public Position returnPos = new Position(), returnRot = new Position();
        public List<Integer> roster = new ArrayList<>();
        /** Downloaded bench is separate from the active four-slot party. Old runs use their roster. */
        public List<Integer> downloadedAvatarIds = new ArrayList<>();
        public List<Integer> downloaded() {
            var ids = new java.util.LinkedHashSet<Integer>(roster);
            if (downloadedAvatarIds != null) ids.addAll(downloadedAvatarIds);
            return List.copyOf(ids);
        }
        /** Native StartRogue field13: excluded paths, independent of the owned avatar roster. */
        public List<Integer> bannedAeonIds = new ArrayList<>();
        public List<Room> rooms = new ArrayList<>();
        public List<Blessing> blessings = new ArrayList<>();
        /** Additive, versioned per-run curio state; old runs own none. */
        public List<Curio> curios = new ArrayList<>();
        public List<Integer> draft = new ArrayList<>();
        public List<Integer> draftPool = new ArrayList<>();
        /** Durable two-step exchange and its last acknowledgement, absent on older saves. */
        public BlessingReforge blessingReforge;
        public List<Actor> actors = new ArrayList<>();
        public List<ShopEntry> shopBuffs = new ArrayList<>();
        public List<ShopEntry> shopMiracles = new ArrayList<>();
        public List<ShopEntry> shopFormulas = new ArrayList<>();
        public int shopRefreshCount, gambleUses, adventureScore, adventureStatus, adventureRoomId;
        public Room currentRoom() { return room(currentSiteId); }
        public Room room(int id) { return rooms.stream().filter(row -> row.siteId == id).findFirst().orElse(null); }
        public boolean pending() { return blessingReforge != null && !blessingReforge.complete || draft != null && !draft.isEmpty(); }
    }
    @Entity(useDiscriminator = false)
    public static final class BlessingReforge {
        public int dropQueue, rewardQueue, droppedBuffId, selectedBuffId, rewardHint;
        public long randomState;
        public boolean complete;
        public List<Blessing> candidates = new ArrayList<>();
        public List<Integer> rewardPool = new ArrayList<>();
    }
    @Entity(useDiscriminator = false)
    public static final class Room {
        public int siteId, roomId, status;
        public boolean cleared;
        /** Explicit operator recovery only; never an earned encounter outcome. */
        public boolean skipped;
        public List<Integer> nextSites = new ArrayList<>();
        public List<Long> defeated = new ArrayList<>();
        public List<MonsterSpawn> monsters = new ArrayList<>();
        /** Optional native dialogue session; only a committed supported outcome can finish its room. */
        public Dialogue dialogue;
    }
    @Entity(useDiscriminator = false)
    public static final class Dialogue {
        public String policyId = "";
        public int handle, npcConfigId, progress, groupId, instId;
        /** Missing on old projection-only sessions. A selected outcome is never paid twice. */
        public int selectedOption, pendingFinishOption;
        /** Stable per-dialogue random stream; selection retries reproduce the same effect plan. */
        public long randomState;
        public boolean closed;
        /** Committed dialogue battle, separate from scene-monster defeat receipts. */
        public DialogueBattle battle;
        public List<Integer> options = new ArrayList<>();
        /** Durable receipts for acyclic multi-stage dialogues; retries replay the recorded branch. */
        public List<DialogueSelection> selections = new ArrayList<>();
        /** Server-selected dynamic arguments. Queries never reroll these saved choices. */
        public List<DialogueArgument> arguments = new ArrayList<>();
    }
    @Entity(useDiscriminator = false)
    public static final class DialogueArgument {
        public int option, arg;
    }
    @Entity(useDiscriminator = false)
    public static final class DialogueSelection {
        public int option;
        public List<Integer> events = new ArrayList<>();
    }
    @Entity(useDiscriminator = false)
    public static final class DialogueBattle {
        public int eventId, stageId, battleId;
        public boolean ready, won;
        /** Version zero preserves the original ordinary-blessing reward; no retroactive path grants. */
        public int rewardPolicyVersion, rewardIndex;
        public List<Integer> rewardPaths = new ArrayList<>();
        public List<Integer> rewardGroups = new ArrayList<>();
        public List<String> rewardCategories = new ArrayList<>();
    }
    @Entity(useDiscriminator = false)
    public static final class MonsterSpawn {
        public int groupId, instId, monsterId;
    }
    @Entity(useDiscriminator = false)
    public static final class Blessing {
        public int id, level;
        public Blessing() {}
        public Blessing(int id, int level) { this.id = id; this.level = level; }
    }
    @Entity(useDiscriminator = false)
    public static final class Curio {
        public int id, policyVersion, useCount, totalCount;
    }
    @Entity(useDiscriminator = false)
    public static final class Actor {
        public int id, hp, sp;
    }
    @Entity(useDiscriminator = false)
    public static final class ShopEntry {
        public int id, level, cost;
        public boolean bought;
    }
}
