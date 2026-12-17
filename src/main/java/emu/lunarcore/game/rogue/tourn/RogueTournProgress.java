package emu.lunarcore.game.rogue.tourn;

import java.util.ArrayList;
import java.util.List;
import dev.morphia.annotations.Entity;
import emu.lunarcore.util.Position;

/** Additive DU state. Missing old BSON fields mean no run, no rewards and no discoveries. */
@Entity(useDiscriminator = false)
public final class RogueTournProgress {
    public int exp;
    public int selectedStyle;
    public List<Integer> claimedExpRewards = new ArrayList<>();
    public List<Integer> completedAreas = new ArrayList<>();
    /** User-requested tutorial policy, distinct from earned clear/XP/claim history. */
    public List<Integer> policyCompletedGuides = new ArrayList<>();
    public List<Integer> discoveredBuffs = new ArrayList<>();
    public List<Integer> discoveredFormulas = new ArrayList<>();
    public List<Integer> discoveredMiracles = new ArrayList<>();
    public int permanentTalentPoints, seasonTalentPoints;
    public List<Integer> permanentTalents = new ArrayList<>();
    public List<Integer> seasonTalents = new ArrayList<>();
    public List<BuildRef> buildRefs = new ArrayList<>();
    public CocoonSession activeCocoon;
    public List<Archive> archives = new ArrayList<>();
    public Run run;
    /** Last confirmed run only: reconnect/retry can repeat the response without crediting it again. */
    public SettlementReceipt lastSettlement;

    @Entity(useDiscriminator = false)
    public static final class SettlementReceipt {
        public int requestedArea, requestedSlot, score, expGain, totalExp;
        public String requestedName = "";
        public boolean settledDirectly;
        public Run run;
        public Archive archive;
    }

    @Entity(useDiscriminator = false)
    public static final class Run {
        public String transNo = "";
        public String policyId = "";
        public int areaId;
        public int mode;
        public int mainTournId = 3;
        public int currentLayer = 1;
        public int status = 1; // doing=1, finished=2, settled=3
        public int levelStatus = 1;
        public int sceneVersion = 1;
        public int coin;
        public int savedMp;
        public int actionSeq;
        public int personaStyle;
        public int owedBuffDrafts;
        public boolean inScene;
        public int returnEntryId;
        public Position returnPos = new Position();
        public Position returnRot = new Position();
        public List<Integer> avatars = new ArrayList<>();
        public List<Actor> actors = new ArrayList<>();
        public List<Layer> layers = new ArrayList<>();
        public List<Buff> buffs = new ArrayList<>();
        public List<Equation> formulas = new ArrayList<>();
        public List<Integer> miracles = new ArrayList<>();
        public List<emu.lunarcore.game.rogue.RogueProgress.ShopEntry> shopBuffs = new ArrayList<>();
        public List<emu.lunarcore.game.rogue.RogueProgress.ShopEntry> shopMiracles = new ArrayList<>();
        public List<emu.lunarcore.game.rogue.RogueProgress.ShopEntry> shopFormulas = new ArrayList<>();
        public int shopRefreshCount, gambleUses, adventureRoomId, adventureScore, adventureStatus;
        public Pending pending;
        public Layer layer() { return currentLayer > 0 && currentLayer <= layers.size() ? layers.get(currentLayer - 1) : null; }
        public Room room() { var layer = layer(); return layer == null ? null : layer.room(); }
        public boolean isLastRoom() { var layer = layer(); return layer != null && currentLayer == layers.size() && layer.currentRoom == layer.rooms.size(); }
    }

    @Entity(useDiscriminator = false)
    public static final class Layer {
        public int index;
        public int layerId;
        public int difficultyId;
        public int currentRoom = 1;
        public int status;
        public List<Room> rooms = new ArrayList<>();
        public Room room() { return currentRoom > 0 && currentRoom <= rooms.size() ? rooms.get(currentRoom - 1) : null; }
    }

    @Entity(useDiscriminator = false)
    public static final class Room {
        public int uniqueId;
        public int index;
        public int roomId;
        public int type;
        public int compositionType;
        public boolean guideSetup;
        public int level;
        public int status; // unseen=0, processing=2, complete=3
        public int planeId;
        public int floorId;
        public int entranceId;
        public int anchorGroup;
        public int anchorId;
        public List<Integer> groups = new ArrayList<>();
        public List<Monster> monsters = new ArrayList<>();
        public List<Integer> defeated = new ArrayList<>();
        public Position pos = new Position();
        public Position rot = new Position();
    }

    @Entity(useDiscriminator = false)
    public static final class Monster {
        public int groupId;
        public int configId;
        public int rogueMonsterId;
        public int npcId;
        public int stageId;
        public int level;
    }

    @Entity(useDiscriminator = false)
    public static final class Buff { public int id; public int level = 1; }
    /** GameAvatar shares its extra HP/SP slots across modes; the suspended DU run owns this copy. */
    @Entity(useDiscriminator = false)
    public static final class Actor { public int id,hp,sp; }
    @Entity(useDiscriminator = false)
    public static final class Equation { public int id,mazeBuffId,mainType,mainCount,subType,subCount;public boolean active; }

    @Entity(useDiscriminator = false)
    public static final class Pending {
        public int queue;
        public int kind; // buff=1, next room=2
        public int nextRoom;
        public List<Integer> options = new ArrayList<>();
        public List<Buff> offers = new ArrayList<>();
    }

    @Entity(useDiscriminator = false)
    public static final class Archive {
        public int slot;
        public String name = "";
        public long time;
        public int score;
        public int expGain;
        public Run run;
    }

    @Entity(useDiscriminator = false)
    public static final class BuildRef {
        public int slot;
        public String name = "";
        public long createdAt, updatedAt;
        public byte[] payload = new byte[0];
    }

    @Entity(useDiscriminator = false)
    public static final class CocoonSession {
        public int cocoonId, difficulty, archiveSlot, challengeCount, battleId;
        public int returnEntryId;
        public Position returnPos = new Position();
        public Position returnRot = new Position();
        public List<Integer> avatars = new ArrayList<>();
    }
}
