package emu.lunarcore.game.player;

import java.util.*;

import org.bson.types.ObjectId;

import com.mongodb.client.model.Filters;

import dev.morphia.annotations.Entity;
import dev.morphia.annotations.Id;
import dev.morphia.annotations.Indexed;

import emu.lunarcore.game.inventory.tabs.InventoryTabType;
import emu.lunarcore.GameConstants;
import emu.lunarcore.LunarCore;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.config.AnchorInfo;
import emu.lunarcore.data.config.FloorInfo;
import emu.lunarcore.data.config.PropInfo;
import emu.lunarcore.data.excel.*;
import emu.lunarcore.game.account.Account;
import emu.lunarcore.game.avatar.AvatarStorage;
import emu.lunarcore.game.avatar.GameAvatar;
import emu.lunarcore.game.avatar.AvatarMultiPath;
import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.battle.BattleExtraProgress;
import emu.lunarcore.game.rogue.chess.ChessRogueManager;
import emu.lunarcore.game.rogue.chess.ChessRogueProgress;
import emu.lunarcore.game.rogue.magic.RogueMagicManager;
import emu.lunarcore.game.rogue.magic.RogueMagicProgress;
import emu.lunarcore.game.prioritya.PriorityAManager;
import emu.lunarcore.game.prioritya.PriorityAProgress;
import emu.lunarcore.game.misc.MiscSystemsManager;
import emu.lunarcore.game.misc.MiscSystemsProgress;
import emu.lunarcore.game.challenge.ChallengeGroupReward;
import emu.lunarcore.game.challenge.ChallengeHistory;
import emu.lunarcore.game.challenge.ChallengeInstance;
import emu.lunarcore.game.challenge.ChallengeManager;
import emu.lunarcore.game.challenge.peak.ChallengePeakInstance;
import emu.lunarcore.game.challenge.peak.ChallengePeakManager;
import emu.lunarcore.game.challenge.peak.ChallengePeakProgress;
import emu.lunarcore.game.challenge.tierce.ChallengeTierceInstance;
import emu.lunarcore.game.challenge.tierce.ChallengeTierceManager;
import emu.lunarcore.game.challenge.tierce.ChallengeTierceProgress;
import emu.lunarcore.game.challenge.horiz.ChallengeHorizInstance;
import emu.lunarcore.game.challenge.horiz.ChallengeHorizManager;
import emu.lunarcore.game.challenge.horiz.ChallengeHorizProgress;
import emu.lunarcore.game.chat.ChatManager;
import emu.lunarcore.game.chat.ChatMessage;
import emu.lunarcore.game.enums.PlaneType;
import emu.lunarcore.game.enums.PropState;
import emu.lunarcore.game.enums.PropType;
import emu.lunarcore.game.friends.FriendList;
import emu.lunarcore.game.friends.Friendship;
import emu.lunarcore.game.gacha.PlayerGachaInfo;
import emu.lunarcore.game.gridfight.GridFightManager;
import emu.lunarcore.game.gridfight.GridFightProgress;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.inventory.Inventory;
import emu.lunarcore.game.mail.Mail;
import emu.lunarcore.game.mail.Mailbox;
import emu.lunarcore.game.rogue.RogueManager;
import emu.lunarcore.game.rogue.RogueProgress;
import emu.lunarcore.game.rogue.tourn.RogueTournManager;
import emu.lunarcore.game.rogue.tourn.RogueTournProgress;
import emu.lunarcore.game.player.lineup.LineupManager;
import emu.lunarcore.game.player.lineup.PlayerExtraLineup;
import emu.lunarcore.game.player.lineup.PlayerLineup;
import emu.lunarcore.game.scene.Scene;
import emu.lunarcore.game.scene.SceneBuff;
import emu.lunarcore.game.scene.entity.EntityProp;
import emu.lunarcore.game.scene.entity.GameEntity;
import emu.lunarcore.game.activity.ActivityManager;
import emu.lunarcore.game.activity.ActivityProgress;
import emu.lunarcore.game.combat.CombatAnalyticsData;
import emu.lunarcore.game.combat.CombatAnalyticsManager;
import emu.lunarcore.game.memoir.MemoirManager;
import emu.lunarcore.game.memoir.MemoirProgress;
import emu.lunarcore.game.mission.MissionManager;
import emu.lunarcore.game.mission.MissionProgress;
import emu.lunarcore.game.trial.TrialInstance;
import emu.lunarcore.game.trial.TrialManager;
import emu.lunarcore.proto.PlayerDisplayInfoOuterClass.PlayerDisplayInfo;
import emu.lunarcore.proto.PlayerMocDisplayInfoOuterClass.PlayerMocDisplayInfo;
import emu.lunarcore.proto.PlayerSimpleInfoOuterClass.PlayerSimpleInfo;
import emu.lunarcore.proto.BoardDataSyncOuterClass.BoardDataSync;
import emu.lunarcore.proto.DisplayAvatarOuterClass.DisplayAvatar;
import emu.lunarcore.proto.FriendOnlineStatusOuterClass.FriendOnlineStatus;
import emu.lunarcore.proto.HeadIconOuterClass.HeadIcon;
import emu.lunarcore.proto.PlatformTypeOuterClass.PlatformType;
import emu.lunarcore.proto.PlayerBasicInfoOuterClass.PlayerBasicInfo;
import emu.lunarcore.proto.PlayerDetailInfoOuterClass.PlayerDetailInfo;
import emu.lunarcore.proto.PlayerSyncScNotifyOuterClass.PlayerSyncScNotify;
import emu.lunarcore.server.game.GameServer;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.game.Syncable;
import emu.lunarcore.server.game.Tickable;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeHeadFrame4752;
import emu.lunarcore.server.packet.send.*;
import emu.lunarcore.util.Location;
import emu.lunarcore.util.Position;
import emu.lunarcore.util.Utils;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import lombok.Getter;
import lombok.Setter;
import us.hebi.quickbuf.RepeatedInt;
import us.hebi.quickbuf.RepeatedMessage;

@Entity(value = "players", useDiscriminator = false)
@Getter
public class Player implements Tickable, Syncable {
    @Id private int uid;
    @Indexed private String accountUid;
    private String name;
    private String signature;
    private int birthday;
    private int headIcon;
    private int headIconFrame;
    private int phoneTheme;
    private int phoneCase;
    private int chatBubble;
    private int currentBgm;
    @Setter private int currentPamSkinId;
    @Setter private int petId;
    private Map<Integer, Integer> curAvatarPaths;
    @Setter private PlayerGender gender;
    
    private int level;
    private int exp; // Total exp
    private int worldLevel;
    private int scoin; // Credits
    private int hcoin; // Jade
    private int mcoin; // Crystals
    private int talentPoints; // Rogue talent points
    
    private int stamina;
    private double staminaReserve;
    private long nextStaminaRecover;

    private transient Battle battle;
    private transient Scene scene;
    private transient int lastCostMpGroupId = -1;
    private transient long lastCostMpTimeMs = 0L;
    private Position pos;
    private Position rot;
    private int planeId;
    private int floorId;
    private int entryId;
    private int worldId;
    
    private long lastActiveTime;
    
    // Player managers
    private transient GameSession session;
    private transient final AvatarStorage avatars;
    private transient final Inventory inventory;
    private transient final ChatManager chatManager;
    private transient final FriendList friendList;
    private transient final Mailbox mailbox;
    private transient final ChallengeManager challengeManager;
    private transient final TrialManager trialManager;
    
    // Activity managers
    
    // Database persistent data
    private LineupManager lineupManager;
    private PlayerGachaInfo gachaInfo;
    private ChallengePeakProgress challengePeakProgress;
    private transient ChallengePeakManager challengePeakManager;
    private ChallengeTierceProgress challengeTierceProgress;
    private transient ChallengeTierceManager challengeTierceManager;
    private ChallengeHorizProgress challengeHorizProgress;
    private transient ChallengeHorizManager challengeHorizManager;
    private GridFightProgress gridFightProgress;
    private transient GridFightManager gridFightManager;
    private RogueProgress rogueProgress;
    private transient RogueManager rogueManager;
    private RogueTournProgress rogueTournProgress;
    private transient RogueTournManager rogueTournManager;
    private MissionProgress missionProgress;
    private transient MissionManager missionManager;
    private ActivityProgress activityProgress;
    private transient ActivityManager activityManager;
    private MemoirProgress memoirProgress;
    private transient MemoirManager memoirManager;
    private CombatAnalyticsData combatAnalytics;
    private transient CombatAnalyticsManager combatAnalyticsManager;
    private BattleExtraProgress battleExtraProgress;
    private ChessRogueProgress chessRogueProgress;
    private transient ChessRogueManager chessRogueManager;
    private MiscSystemsProgress miscSystemsProgress;
    private transient MiscSystemsManager miscSystemsManager;
    private RogueMagicProgress rogueMagicProgress;
    private transient RogueMagicManager rogueMagicManager;
    private PriorityAProgress priorityAProgress;
    private transient PriorityAManager priorityAManager;
    private List<ObjectId> assistAvatars;
    private List<ObjectId> displayAvatars;

    // Instance
    private transient PlayerGameInstance instance;
    
    // Etc
    private transient boolean isNew;
    private transient boolean loggedIn;
    private transient boolean inAnchorRange;
    private transient int nextBattleId;
    private transient PlayerUnlockData unlocks;
    private transient Int2ObjectMap<SceneBuff> foodBuffs;
    
    @Setter private transient boolean paused;
    
    @Deprecated // Morphia only
    public Player() {
        this.gender = PlayerGender.GENDER_MAN;
        this.foodBuffs = new Int2ObjectOpenHashMap<>();
        this.assistAvatars = new ArrayList<>();
        this.displayAvatars = new ArrayList<>();
        this.curAvatarPaths = new HashMap<>();
        
        this.avatars = new AvatarStorage(this);
        this.inventory = new Inventory(this);
        this.chatManager = new ChatManager(this);
        this.friendList = new FriendList(this);
        this.mailbox = new Mailbox(this);
        this.challengeManager = new ChallengeManager(this);
        this.trialManager = new TrialManager(this);
    }

    // Called when player is created
    public Player(GameSession session) {
        this();
        this.session = session;
        this.accountUid = getAccount().getUid();
        this.isNew = true;
        this.initUid();
        this.resetPosition();
        this.setLevel(LunarCore.getConfig().getServerOptions().startTrailblazerLevel);
        
        // Setup player data
        this.name = GameConstants.DEFAULT_NAME;
        this.signature = "";
        this.phoneTheme = 221000;
        this.chatBubble = 220000;
        this.currentPamSkinId = 25200;
        this.stamina = GameConstants.MAX_STAMINA;
        this.nextStaminaRecover = System.currentTimeMillis();

        this.currentBgm = 210000;
        
        this.lineupManager = new LineupManager(this);
        this.gachaInfo = new PlayerGachaInfo();
        this.unlocks = new PlayerUnlockData(this);
        
        // Set default head icon for the player
        if (GameConstants.DEFAULT_HEAD_ICONS.length > 0) {
            this.headIcon = GameConstants.DEFAULT_HEAD_ICONS[0];
        }
        
        // Setup hero paths
        this.getAvatars().validateMultiPaths();

        // Give us the main character
        // TODO script tutorial
        GameAvatar avatar = new GameAvatar(GameConstants.TRAILBLAZER_AVATAR_ID);
        this.addAvatar(avatar);
        this.getCurrentLineup().getAvatars().add(avatar.getAvatarId());
        this.getCurrentLineup().save();
    }

    public GameServer getServer() {
        return session.getServer();
    }

    // Additive embedded data: existing player documents need no migration.
    public synchronized ChallengePeakProgress getChallengePeakProgress() {
        if (this.challengePeakProgress == null) this.challengePeakProgress = new ChallengePeakProgress();
        return this.challengePeakProgress;
    }

    public synchronized ChallengePeakManager getChallengePeakManager() {
        if (this.challengePeakManager == null) this.challengePeakManager = new ChallengePeakManager(this);
        return this.challengePeakManager;
    }

    public synchronized MemoirProgress getMemoirProgress() {
        if (this.memoirProgress == null) this.memoirProgress = new MemoirProgress();
        return this.memoirProgress;
    }

    public synchronized MemoirManager getMemoirManager() {
        if (this.memoirManager == null) this.memoirManager = new MemoirManager(this, getMemoirProgress());
        return this.memoirManager;
    }

    public synchronized CombatAnalyticsData getCombatAnalyticsData() {
        if (this.combatAnalytics == null) this.combatAnalytics = new CombatAnalyticsData();
        return this.combatAnalytics;
    }

    public synchronized CombatAnalyticsManager getCombatAnalyticsManager() {
        if (this.combatAnalyticsManager == null) {
            this.combatAnalyticsManager = new CombatAnalyticsManager(this, getCombatAnalyticsData());
        }
        return this.combatAnalyticsManager;
    }

    public synchronized ChallengeTierceProgress getChallengeTierceProgress() {
        if (this.challengeTierceProgress == null) this.challengeTierceProgress = new ChallengeTierceProgress();
        return this.challengeTierceProgress;
    }

    public synchronized ChallengeTierceManager getChallengeTierceManager() {
        if (this.challengeTierceManager == null) this.challengeTierceManager = new ChallengeTierceManager(this);
        return this.challengeTierceManager;
    }

    public synchronized ChallengeHorizProgress getChallengeHorizProgress() {
        if (this.challengeHorizProgress == null) this.challengeHorizProgress = new ChallengeHorizProgress();
        return this.challengeHorizProgress;
    }

    public synchronized ChallengeHorizManager getChallengeHorizManager() {
        if (this.challengeHorizManager == null) this.challengeHorizManager = new ChallengeHorizManager(this);
        return this.challengeHorizManager;
    }

    /** Currency and its Tierce grant receipt share one Mongo document and one save. */
    public synchronized void beginTierceRewardClaim(ChallengeTierceProgress.RewardClaim claim) {
        var claims = getChallengeTierceProgress().rewardClaims;
        if (claims.stream().anyMatch(previous -> previous.groupId == claim.groupId))
            throw new IllegalStateException("Tierce reward already started");
        int oldHcoin = hcoin, oldScoin = scoin;
        try {
            for (var item : claim.items) {
                if (item.id == 1) hcoin = Math.addExact(hcoin, item.count);
                if (item.id == 2) scoin = Math.addExact(scoin, item.count);
            }
            claims.add(claim);
            save();
        } catch (RuntimeException failure) {
            // An acknowledged document may exist even when the driver lost its reply.
            // Verify the exact plan before deciding whether the local save can be retried.
            try {
                var stored = LunarCore.getGameDatabase().getObjectByUid(Player.class, getUid());
                if (stored != null && stored.challengeTierceProgress != null) {
                    var saved = stored.challengeTierceProgress.rewardClaims.stream()
                            .filter(value -> value.groupId == claim.groupId && value.challengeId == claim.challengeId
                                    && value.rewardId == claim.rewardId && value.items.size() == claim.items.size()
                                    && value.items.stream().allMatch(item -> claim.items.stream()
                                        .anyMatch(expected -> item.id == expected.id && item.count == expected.count)))
                            .findFirst().orElse(null);
                    if (saved != null) {
                        hcoin = stored.hcoin; scoin = stored.scoin; claim.complete = saved.complete;
                        return;
                    }
                }
            } catch (RuntimeException readFailure) { failure.addSuppressed(readFailure); }
            hcoin = oldHcoin; scoin = oldScoin; claims.remove(claim);
            throw failure;
        }
    }

    public synchronized GridFightProgress getGridFightProgress() {
        if (this.gridFightProgress == null) this.gridFightProgress = new GridFightProgress();
        return this.gridFightProgress;
    }

    public synchronized GridFightManager getGridFightManager() {
        if (this.gridFightManager == null) this.gridFightManager = new GridFightManager(this);
        return this.gridFightManager;
    }

    public synchronized RogueProgress getRogueProgress() {
        if (this.rogueProgress == null) this.rogueProgress = new RogueProgress();
        return this.rogueProgress;
    }

    public synchronized RogueManager getRogueManager() {
        if (this.rogueManager == null) this.rogueManager = new RogueManager(this);
        return this.rogueManager;
    }

    public synchronized MissionProgress getMissionProgress() {
        if (this.missionProgress == null) this.missionProgress = new MissionProgress();
        return this.missionProgress;
    }

    public synchronized MissionManager getMissionManager() {
        if (this.missionManager == null) this.missionManager = new MissionManager(this, getMissionProgress());
        return this.missionManager;
    }

    public synchronized ActivityProgress getActivityProgress() {
        if (this.activityProgress == null) this.activityProgress = new ActivityProgress();
        return this.activityProgress;
    }

    public synchronized ActivityManager getActivityManager() {
        if (this.activityManager == null) this.activityManager = new ActivityManager(this, getActivityProgress());
        return this.activityManager;
    }

    public synchronized BattleExtraProgress getBattleExtraProgress() {
        if (this.battleExtraProgress == null) this.battleExtraProgress = new BattleExtraProgress();
        return this.battleExtraProgress;
    }

    public synchronized ChessRogueProgress getChessRogueProgress() {
        if (this.chessRogueProgress == null) this.chessRogueProgress = new ChessRogueProgress();
        return this.chessRogueProgress;
    }

    public synchronized ChessRogueManager getChessRogueManager() {
        if (this.chessRogueManager == null) this.chessRogueManager = new ChessRogueManager(this, getChessRogueProgress());
        return this.chessRogueManager;
    }

    public synchronized MiscSystemsProgress getMiscSystemsProgress() {
        if (this.miscSystemsProgress == null) this.miscSystemsProgress = new MiscSystemsProgress();
        return this.miscSystemsProgress;
    }

    public synchronized MiscSystemsManager getMiscSystemsManager() {
        if (this.miscSystemsManager == null) this.miscSystemsManager = new MiscSystemsManager(this, getMiscSystemsProgress());
        return this.miscSystemsManager;
    }

    public synchronized RogueMagicProgress getRogueMagicProgress() {
        if (this.rogueMagicProgress == null) this.rogueMagicProgress = new RogueMagicProgress();
        return this.rogueMagicProgress;
    }

    public synchronized RogueMagicManager getRogueMagicManager() {
        if (this.rogueMagicManager == null) this.rogueMagicManager = new RogueMagicManager(this, getRogueMagicProgress());
        return this.rogueMagicManager;
    }

    public synchronized PriorityAProgress getPriorityAProgress() {
        if (this.priorityAProgress == null) this.priorityAProgress = new PriorityAProgress();
        return this.priorityAProgress;
    }

    public synchronized PriorityAManager getPriorityAManager() {
        if (this.priorityAManager == null) this.priorityAManager = new PriorityAManager(this, getPriorityAProgress());
        return this.priorityAManager;
    }

    /** Stamina, XP and the immutable immersion plan commit together in this player document. */
    public synchronized void beginImmersionClaim(RogueProgress.ImmersionClaim claim) {
        var progress = getRogueProgress();
        if (progress.immersionClaims == null) progress.immersionClaims = new java.util.ArrayList<>();
        if (progress.immersionClaims.stream().anyMatch(value -> value.id.equals(claim.id)))
            throw new IllegalStateException("Immersion claim already exists");
        var oldClaims = progress.immersionClaims; var oldExchanges = progress.immersionExchanges;
        pruneImmersionJournal(claim.connectionId);
        progress.immersionClaims.add(claim);
        try { updateImmersionClaim(claim, true, false); }
        catch (RuntimeException failure) { progress.immersionClaims = oldClaims; progress.immersionExchanges = oldExchanges; throw failure; }
    }

    private void pruneImmersionJournal(String connectionId) {
        var progress = getRogueProgress(); String currentRun = progress.run == null ? null : progress.run.immersionId;
        var claims = new java.util.ArrayList<RogueProgress.ImmersionClaim>();
        if (progress.immersionClaims != null) for (var claim : progress.immersionClaims)
            if (!claim.complete || java.util.Objects.equals(claim.runId, currentRun) || connectionId.equals(claim.connectionId)) claims.add(claim);
        var exchanges = new java.util.ArrayList<RogueProgress.ImmersionExchange>();
        if (progress.immersionExchanges != null) for (var exchange : progress.immersionExchanges)
            if (connectionId.equals(exchange.connectionId)) exchanges.add(exchange);
        progress.immersionClaims = claims; progress.immersionExchanges = exchanges;
    }

    public synchronized void finishImmersionClaim(RogueProgress.ImmersionClaim claim) {
        if (!claim.paid) throw new IllegalStateException("Unpaid immersion claim");
        updateImmersionClaim(claim, false, true);
    }

    /** Exchange keys and consume stamina in the same durable player write. */
    public synchronized void exchangeImmersionKeys(RogueProgress.ImmersionExchange exchange, int cost, int softCap) {
        var progress = getRogueProgress();
        if (progress.immersionExchanges == null) progress.immersionExchanges = new java.util.ArrayList<>();
        int previousStamina = stamina, previousKeys = progress.immersionKeys;
        if (exchange.count < 1 || cost < 1 || stamina < cost || progress.immersionKeys > softCap - exchange.count)
            throw new IllegalStateException("Invalid immersion exchange");
        var oldClaims = progress.immersionClaims; var oldExchanges = progress.immersionExchanges;
        pruneImmersionJournal(exchange.connectionId);
        try {
            stamina -= cost; progress.immersionKeys += exchange.count; progress.immersionExchanges.add(exchange); save();
        } catch (RuntimeException failure) {
            try {
                var stored = LunarCore.getGameDatabase().getObjectByUid(Player.class, getUid());
                if (stored != null && stored.rogueProgress != null && stored.rogueProgress.immersionExchanges != null
                        && stored.rogueProgress.immersionExchanges.stream().anyMatch(value -> value.packetId == exchange.packetId
                            && value.count == exchange.count && exchange.connectionId.equals(value.connectionId))) {
                    stamina = stored.stamina; progress.immersionKeys = stored.rogueProgress.immersionKeys; return;
                }
            } catch (RuntimeException readFailure) { failure.addSuppressed(readFailure); }
            stamina = previousStamina; progress.immersionKeys = previousKeys;
            progress.immersionClaims = oldClaims; progress.immersionExchanges = oldExchanges; throw failure;
        }
    }

    private void updateImmersionClaim(RogueProgress.ImmersionClaim claim, boolean pay, boolean finish) {
        int oldStamina = stamina, oldExp = exp, oldLevel = level, oldWorld = worldLevel, oldScoin = scoin;
        int oldKeys = getRogueProgress().immersionKeys;
        boolean oldPaid = claim.paid, oldComplete = claim.complete;
        try {
            if (pay && !claim.paid) {
                if (claim.useKey) {
                    if (getRogueProgress().immersionKeys < 1) throw new IllegalStateException("Not enough immersion keys");
                    getRogueProgress().immersionKeys--;
                } else {
                    if (stamina < claim.staminaCost) throw new IllegalStateException("Not enough immersion stamina");
                    stamina -= claim.staminaCost;
                }
                exp = Math.addExact(exp, claim.trailblazeExp);
                scoin = Math.addExact(scoin, claim.credits);
                while (level < GameConstants.MAX_TRAILBLAZER_LEVEL) {
                    int required = GameData.getPlayerExpRequired(level + 1);
                    if (required <= 0 || exp < required) break;
                    level++;
                }
                if (LunarCore.getConfig().getServerOptions().autoUpgradeWorldLevel)
                    for (int i = 0; i < GameConstants.WORLD_LEVEL_UPGRADES.length; i++)
                        if (level >= GameConstants.WORLD_LEVEL_UPGRADES[i]) worldLevel = Math.max(worldLevel, i);
                claim.paid = true;
            }
            if (finish) claim.complete = true;
            save();
        } catch (RuntimeException failure) {
            try {
                var stored = LunarCore.getGameDatabase().getObjectByUid(Player.class, getUid());
                if (stored != null && stored.rogueProgress != null && stored.rogueProgress.immersionClaims != null) {
                    var saved = stored.rogueProgress.immersionClaims.stream().filter(value -> claim.id.equals(value.id))
                            .findFirst().orElse(null);
                    if (saved != null && (!pay || saved.paid) && (!finish || saved.complete)) {
                        stamina = stored.stamina; exp = stored.exp; level = stored.level; worldLevel = stored.worldLevel; scoin = stored.scoin;
                        getRogueProgress().immersionKeys = stored.rogueProgress.immersionKeys;
                        claim.paid = saved.paid; claim.complete = saved.complete; return;
                    }
                }
            } catch (RuntimeException readFailure) { failure.addSuppressed(readFailure); }
            stamina = oldStamina; exp = oldExp; level = oldLevel; worldLevel = oldWorld; scoin = oldScoin;
            getRogueProgress().immersionKeys = oldKeys;
            claim.paid = oldPaid; claim.complete = oldComplete; throw failure;
        }
    }

    public synchronized RogueTournProgress getRogueTournProgress() {
        if (this.rogueTournProgress == null) this.rogueTournProgress = new RogueTournProgress();
        return this.rogueTournProgress;
    }

    public synchronized RogueTournManager getRogueTournManager() {
        if (this.rogueTournManager == null) this.rogueTournManager = new RogueTournManager(this);
        return this.rogueTournManager;
    }
    
    public Account getAccount() {
        return session.getAccount();
    }

    public void setLevel(int lvl) {
        int oldLevel = this.level;
        int newLevel = Math.max(Math.min(lvl, GameConstants.MAX_TRAILBLAZER_LEVEL), 1);
        this.onLevelChange(oldLevel, newLevel);
        
        this.level = newLevel;
        this.exp = GameData.getPlayerExpRequired(this.level);
        
        if (this.isOnline()) {
            this.getSession().send(new PacketPlayerSyncScNotify(this));
            this.save();
        }
    }
    
    private void onLevelChange(int oldLevel, int newLevel) {
        // Auto upgrades the player's world level when they level up to the right level
        if (LunarCore.getConfig().getServerOptions().autoUpgradeWorldLevel) {
            int maxWorldLevel = 0;
            
            for (int i = 0; i < GameConstants.WORLD_LEVEL_UPGRADES.length; i++) {
                if (newLevel >= GameConstants.WORLD_LEVEL_UPGRADES[i]) {
                    maxWorldLevel = i;
                } else {
                    break;
                }
            }
            
            if (maxWorldLevel > this.getWorldLevel()) {
                this.setWorldLevel(maxWorldLevel);
            }
        }
    }
    
    public boolean isOnline() {
        return this.getSession() != null && this.loggedIn;
    }

    public void setSession(GameSession session) {
        if (this.session == null) {
            this.session = session;
        }
    }
    
    public boolean setNickname(String nickname) {
        if (nickname != this.name && nickname.length() <= 32) {
            this.name = nickname;
            this.sendPacket(new PacketPlayerSyncScNotify(this));
            this.save();
            return true;
        }
        
        return false;
    }
    
    public void setSignature(String signature) {
        if (signature.length() > 50) { // Client's max signature length is 50
            signature = signature.substring(0, 49);
        }
        this.signature = signature;
        this.save();
    }
    
    public int setBirthday(int birthday) {
        if (this.birthday == 0) {
            int month = birthday / 100;
            int day = birthday % 100;
            
            if (month >= 1 && month <= 12 && day >= 1 && day <= 31) {
                this.birthday = birthday;
                this.save();
                return this.birthday;
            }
        }
        
        return 0;
    }
    
    public void setWorldLevel(int level) {
        if (this.worldLevel == level) {
            return;
        }
        
        this.worldLevel = level;
        
        if (this.isOnline()) {
            this.save();
            this.getSession().send(new PacketPlayerSyncScNotify(this));
        }
    }

    public int getCurrentBgm() {
        if (this.currentBgm == 0) {
            this.currentBgm = 210000;
            this.save();
        }
        return this.currentBgm;
    }

    public void setCurrentBgm(int musicId) {
        this.currentBgm = musicId;
        this.save();
    }
    
    public void resetPosition() {
        if (this.isOnline()) {
            return;
        }
        
        this.pos = GameConstants.START_POS.clone();
        this.rot = new Position();
        this.planeId = GameConstants.START_PLANE_ID;
        this.floorId = GameConstants.START_FLOOR_ID;
        this.entryId = GameConstants.START_ENTRY_ID;
    }

    public boolean addAvatar(GameAvatar avatar) {
        return getAvatars().addAvatar(avatar);
    }

    public GameAvatar getAvatarById(int avatarId) {
        return getAvatars().getAvatarById(avatarId);
    }
    
    public GameAvatar getAvatarById(ObjectId id) {
        return getAvatars().getAvatarById(id);
    }
    
    public boolean setHeadIcon(int id) {
        if (this.getUnlocks().getHeadIcons().contains(id)) {
            this.headIcon = id;
            if (this.isLoggedIn()) {
                this.save();
            }
            return true;
        }
        return false;
    }

    public boolean setHeadIconFrame(int id) {
        if (id == 0) {
            this.headIconFrame = 0;
            if (this.isLoggedIn()) {
                this.save();
            }
            return true;
        }
        if (this.getUnlocks().getHeadIconFrames().contains(id)) {
            this.headIconFrame = id;
            if (this.isLoggedIn()) {
                this.save();
            }
            return true;
        }
        return false;
    }

    public boolean setPhoneCase(int id) {
        if (id > 0 && (this.getUnlocks().getPhoneCases().contains(id)
                || emu.lunarcore.game.prioritya.PriorityAGameData.get().validPhoneCaseIds().contains(id))) {
            this.getUnlocks().addPhoneCase(id);
            this.phoneCase = id;
            if (this.isLoggedIn()) {
                this.save();
            }
            return true;
        }
        return false;
    }

    public void markCostMpPaid(int attackedGroupId) {
        this.lastCostMpGroupId = attackedGroupId;
        this.lastCostMpTimeMs = System.currentTimeMillis();
    }

    public boolean consumeCostMpAlreadyPaid(int attackedGroupId) {
        long now = System.currentTimeMillis();
        if (this.lastCostMpGroupId == attackedGroupId && (now - this.lastCostMpTimeMs) <= 10_000L) {
            this.lastCostMpGroupId = -1;
            this.lastCostMpTimeMs = 0L;
            return true;
        }
        return false;
    }
    
    public boolean setChatBubble(int id) {
        if (this.getUnlocks().getChatBubbles().contains(id)) {
            this.chatBubble = id;
            this.save();
            this.sendPacket(new PacketPlayerSyncScNotify(this));
            return true;
        }
        return false;
    }
    
    public boolean setPhoneTheme(int id) {
        if (this.getUnlocks().getPhoneThemes().contains(id)) {
            this.phoneTheme = id;
            this.save();
            this.sendPacket(new PacketPlayerSyncScNotify(this));
            return true;
        }
        return false;
    }
    
    public PlayerLineup getCurrentLineup() {
        return this.getLineupManager().getCurrentLineup();
    }
    
    public GameAvatar getCurrentLeaderAvatar() {
        return this.getLineupManager().getCurrentLeaderAvatar();
    }

    private void initUid() {
        if (this.uid > 0) return;

        int nextUid = session.getAccount().getReservedPlayerUid();

        if (nextUid == GameConstants.SERVER_CONSOLE_UID) {
            nextUid = 0;
        }

        while (nextUid == 0 || LunarCore.getGameDatabase().checkIfObjectExists(Player.class, nextUid)) {
            nextUid = LunarCore.getGameDatabase().getNextObjectId(Player.class);
        }

        this.uid = nextUid;
    }

    public void addSCoin(int amount) {
        int newAmount = Utils.safeAdd(this.scoin, amount);
        if (this.scoin != newAmount) {
            this.scoin = newAmount;
            this.sendPacket(new PacketPlayerSyncScNotify(this));
        }
    }

    public void addHCoin(int amount) {
        int newAmount = Utils.safeAdd(this.hcoin, amount);
        if (this.hcoin != newAmount) {
            this.hcoin = newAmount;
            this.sendPacket(new PacketPlayerSyncScNotify(this));
        }
    }

    public void addMCoin(int amount) {
        int newAmount = Utils.safeAdd(this.mcoin, amount);
        if (this.mcoin != newAmount) {
            this.mcoin = newAmount;
            this.sendPacket(new PacketPlayerSyncScNotify(this));
        }
    }
    
    public void addExp(int amount) {
        // Setup
        int oldLevel = this.level;
        int expRequired = GameData.getPlayerExpRequired(level + 1);

        // Add exp
        this.exp += amount;

        // Check for level ups
        while (this.exp >= expRequired && expRequired > 0) {
            this.level += 1;
            expRequired = GameData.getPlayerExpRequired(this.level + 1);
        }

        // Update level and change property
        if (oldLevel != this.level) {
            this.onLevelChange(oldLevel, this.level);
        }
        
        // Save to database
        this.save();

        // Send packet
        this.sendPacket(new PacketPlayerSyncScNotify(this));
    }

    public int getDisplayExp() {
        return this.exp - GameData.getPlayerExpRequired(this.level);
    }
    
    public int getCurAvatarPathId(int baseAvatarId) {
        return this.getCurAvatarPaths().getOrDefault(baseAvatarId, 0);
    }
    
    public AvatarMultiPath getCurAvatarPath(int baseAvatarId) {
        int pathId = this.getCurAvatarPathId(baseAvatarId);
        return this.getAvatars().getMultiPathById(pathId);
    }
    
    public int setAvatarPath(int pathId) {
        // Get excel
        var excel = GameData.getMultiplePathAvatarExcelMap().get(pathId);
        if (excel == null) return 0;
        
        // Get path data
        AvatarMultiPath path = this.getAvatars().getMultiPathById(pathId);
        if (path == null) return 0;
        
        // Get avatar data
        GameAvatar avatar = this.getAvatarById(excel.getBaseAvatarID());
        if (avatar == null) return 0;
        
        // Set new avatar path
        avatar.setMultiPath(path);
        
        // Set gender if we are changing the main character
        if (excel.getBaseAvatarID() == GameConstants.TRAILBLAZER_AVATAR_ID && excel.getGender() != null) {
            this.gender = excel.getGender();
        }
        
        // Set current avatar path and save to database
        this.getCurAvatarPaths().put(excel.getBaseAvatarID(), pathId);
        this.save();

        // Sync with client
        this.sendPacket(new PacketAvatarPathChangedNotify(avatar, path));
        this.sendPacket(new PacketPlayerSyncScNotify(avatar));
        
        // Success
        return pathId;
    }
    
    public int getNextBattleId() {
        return ++nextBattleId;
    }
    
    public boolean isInBattle() {
        return this.battle != null;
    }
    
    public void setBattle(Battle battle) {
        // Set battle first
        this.battle = battle;
        // Scene handler
        if (this.getScene() != null) {
            this.getScene().onBattleStart(battle);
        }
    }
    
    public void forceQuitBattle() {
        if (this.battle != null) {
            this.battle = null;
            this.getSession().send(CmdId.QuitBattleScNotify);  
        }
    }
    
    public synchronized void setInstance(PlayerGameInstance instance) {
        // Sanity check 
        if (this.instance == instance) return;
        
        // Handle event
        if (this.instance != null) {
            this.instance.onLeave();
        }
        
        // Set new isntance
        this.instance = instance;
    }
    
    public synchronized <T extends PlayerGameInstance> T getInstance(Class<T> instanceType) {
        // Make sure we have an object to cast to
        if (this.instance == null) {
            return null;
        }
        
        // Cast to our activity type
        if (instanceType.isInstance(this.instance)) {
            return instanceType.cast(this.instance);
        }
        
        return null;
    }

    public void addStamina(int amount) {
        this.stamina = Utils.safeAdd(this.stamina, amount);
        this.sendPacket(new PacketStaminaInfoScNotify(this));
    }
    
    public void spendStamina(int amount) {
        if (!LunarCore.getConfig().getServerOptions().spendStamina) {
            return;
        }
        
        this.stamina = Math.max(this.stamina - amount, 0);
        this.sendPacket(new PacketStaminaInfoScNotify(this));
    }
    
    public int exchangeReserveStamina(int amount) {
        // Sanity checks
        if (amount <= 0 || this.staminaReserve < amount) {
            return 0;
        }
        
        this.staminaReserve -= amount;
        this.stamina += amount;
        
        // Update to client
        this.sendPacket(new PacketStaminaInfoScNotify(this));
        
        return amount;
    }
    
    private void updateStamina(long timestamp) {
        // Setup on change flag
        boolean hasChanged = false;
        
        // Check if we can add stamina
        while (timestamp >= this.nextStaminaRecover) {
            // Add stamina
            if (this.stamina < GameConstants.MAX_STAMINA) {
                this.stamina += 1;
                hasChanged = true;
            } else if (this.stamina < GameConstants.MAX_STAMINA_RESERVE) {
                double rate = LunarCore.getConfig().getServerOptions().getStaminaReserveRecoveryRate();
                double amount = (timestamp - this.nextStaminaRecover) / (rate * 1000D);
                this.staminaReserve = Math.min(this.staminaReserve + amount, GameConstants.MAX_STAMINA_RESERVE);
                hasChanged = true;
            }
            
            // Calculate next stamina recover time
            if (this.stamina >= GameConstants.MAX_STAMINA) {
                this.nextStaminaRecover = timestamp;
            }
            
            this.nextStaminaRecover += LunarCore.getConfig().getServerOptions().getStaminaRecoveryRate() * 1000;
        }
        
        // Send packet
        if (hasChanged && this.isOnline()) {
            this.getSession().send(new PacketStaminaInfoScNotify(this));
        }
    }
    
    public synchronized boolean addFoodBuff(int type, ItemUseExcel itemUseExcel) {
        // Get maze excel
        var excel = GameData.getMazeBuffExcelMap().get(itemUseExcel.getMazeBuffID(), 1);
        if (excel == null) return false;
        
        // Create new buff
        var buff = new SceneBuff(itemUseExcel.getMazeBuffID());
        buff.setCount(Math.max(itemUseExcel.getActivityCount(), 1));
        
        int avatarEntityId = getCurrentLeaderAvatar().getEntityId();
        var oldBuff = this.getFoodBuffs().put(type, buff);
        
        // Send packets
        if (oldBuff != null) {
            this.sendPacket(new PacketSyncEntityBuffChangeListScNotify(avatarEntityId, oldBuff.getBuffId()));
        }
        
        this.sendPacket(new PacketSyncEntityBuffChangeListScNotify(avatarEntityId, buff));
        return true;
    }
    
    public synchronized boolean removeFoodBuffs(int amount) {
        // Sanity check
        if (getFoodBuffs().size() == 0) return false;
        
        // Cache current avatar entity id
        int avatarEntityId = getCurrentLeaderAvatar().getEntityId();
        
        // Remove and send packet for each buff removed
        for (var it = getFoodBuffs().int2ObjectEntrySet().iterator(); it.hasNext();) {
            var entry = it.next();
            var buff = entry.getValue();
            
            if (buff.decrementAndGet() <= 0) {
                it.remove();
                this.sendPacket(new PacketSyncEntityBuffChangeListScNotify(avatarEntityId, buff.getBuffId()));
            } else {
                this.sendPacket(new PacketSyncEntityBuffChangeListScNotify(avatarEntityId, buff));
            }
        }
        
        return true;
    }
    
    public EntityProp interactWithProp(int interactId, int propEntityId) {
        // Sanity
        if (this.getScene() == null) return null;
        
        // Get entity so we can cast it to a prop
        GameEntity entity = getScene().getEntityById(propEntityId);
        
        EntityProp prop = null;
        if (entity instanceof EntityProp) {
            prop = (EntityProp) entity;
        } else {
            return null;
        }
        
        // Get interact handler
        InteractExcel interactExcel = GameData.getInteractExcelMap().get(interactId);
        PropState oldState = prop.getState();
        PropState candidateState = interactExcel != null ? interactExcel.getTargetState() : null;
        if (candidateState == null) {
            if (prop.getExcel().getPropType() == PropType.PROP_TREASURE_CHEST
                    && (oldState == PropState.ChestClosed || oldState == PropState.Closed)) {
                candidateState = PropState.ChestUsed;
            } else {
                return prop;
            }
        }
        final PropState newState = candidateState;
        
        // Set group and prop state
        this.sendPacket(new PacketGroupStateChangeScNotify(getEntryId(), prop.getGroupId(), newState));
        prop.setState(newState);
        
        // Handle any extra interaction actions
        switch (prop.getExcel().getPropType()) {
            case PROP_DESTRUCT -> {
                if (prop.getState() == PropState.Closed) {
                    // Open chest
                    prop.setState(PropState.Open);
                } else {
                    prop.setState(PropState.Closed);
                }
            }
            case PROP_TREASURE_CHEST -> {
                if ((oldState == PropState.ChestClosed || oldState == PropState.Closed)
                        && (newState == PropState.ChestUsed || newState == PropState.Open)) {
                    // Handle drops
                    var drops = this.getServer().getDropService().calculateChestDrops(getScene().getWorldId(), prop.getPropId());
                    if (drops == null || drops.isEmpty()) {
                        drops = new emu.lunarcore.game.inventory.ItemParamMap();
                        drops.add(GameConstants.MATERIAL_HCOIN_ID, 5);
                        drops.add(GameConstants.MATERIAL_COIN_ID, 1000);
                    }
                    this.getScene().removeAllMapPropDefInfo();
                    this.sendPacket(new PacketMarkChestChangedScNotify(new ArrayList<>()));
                    this.getInventory().addItems(drops, true);
                }
            }
            case PROP_MAZE_PUZZLE -> {
                // Trigger event
                if (newState == PropState.Open || newState == PropState.Closed) {
                    // Unlock everything in the prop's group
                    for (var p : getScene().getEntitiesByGroup(EntityProp.class, prop.getGroupId())) {
                        if (p.getPropType() == PropType.PROP_TREASURE_CHEST) {
                            p.setState(PropState.ChestClosed);
                        } else if (p.getPropType() == PropType.PROP_MAZE_PUZZLE) {
                            // Skip
                        } else {
                            p.setState(PropState.Open);
                        }
                    }
                }
            }
            case PROP_ORDINARY -> {
                if (prop.getPropInfo() != null && prop.getPropInfo().isCommonConsole()) {
                    // Set platform states
                    getScene().getEntitiesByGroup(EntityProp.class, prop.getGroupId())
                        .stream()
                        .filter(p -> p.getExcel().getPropType() == PropType.PROP_PLATFORM)
                        .forEach(p -> p.setState(newState));
                } else if (prop.getPropId() == 104039) {
                    // Purification prop
                    getScene().getEntitiesByGroup(EntityProp.class, prop.getGroupId())
                        .stream()
                        .filter(p -> p.getPropId() == 104038)
                        .forEach(p -> p.setState(newState));
                }
            }
            default -> {
                // Skip
            }
        }
        
        // Return prop when we are done
        return prop;
    }

    public void onMove() {
        // Sanity
        if (this.getScene() == null) return;

        // Check anchors. We can optimize this later.
        EntityProp nearestAnchor = this.getScene().getNearestSpring(25_000_000); // 5000^2
        boolean isInRange = nearestAnchor != null;
        
        // Only heal if player isnt already in anchor range
        if (isInRange && isInRange != this.inAnchorRange) {
            this.getCurrentLineup().heal(10000, true);
        }
        this.inAnchorRange = isInRange;
    }
    
    public void moveTo(int entryId, Position pos) {
        this.entryId = entryId;
        this.moveTo(pos);
    }

    public void moveTo(int entryId, Position pos, Position rot) {
        this.entryId = entryId;
        this.moveTo(pos, rot);
    }
    
    public void moveTo(Position pos) {
        this.getPos().set(pos);
        this.sendPacket(new PacketSceneEntityMoveScNotify(this));
    }
     
    public void moveTo(Position pos, Position rot) {
        this.getPos().set(pos);
        this.getRot().set(rot);
        this.sendPacket(new PacketSceneEntityMoveScNotify(this));
    }
    
    public boolean enterScene(int entryId, int teleportId, boolean sendPacket) {
        // Get map entrance excel
        MapEntranceExcel entry = GameData.getMapEntranceExcelMap().get(entryId);
        if (entry == null) return false;
        
        // Get floor info
        FloorInfo floor = GameData.getFloorInfo(entry.getPlaneID(), entry.getFloorID());
        if (floor == null) return false;
        
        // Get teleport anchor info (contains position) from the entry id
        int startGroup = entry.getStartGroupID();
        int anchorId = entry.getStartAnchorID();
        
        if (teleportId != 0) {
            PropInfo teleport = floor.getCachedTeleports().get(teleportId);
            if (teleport != null) {
                startGroup = teleport.getAnchorGroupID();
                anchorId = teleport.getAnchorID();
            }
        } else if (anchorId == 0) {
            var group = floor.getGroupInfoByIndex(floor.getStartGroupIndex());
            if (group == null) return false;
            
            startGroup = group.getId();
            anchorId = floor.getStartAnchorID();
        }
        
        AnchorInfo anchor = floor.getAnchorInfo(startGroup, anchorId);
        if (anchor == null) return false;

        // Move player to scene
        return this.loadScene(entry.getPlaneID(), entry.getFloorID(), entry.getId(), anchor.getPos(), anchor.getRot(), sendPacket);
    }

    public boolean loadScene(int planeId, int floorId, int entryId, Position pos, Position rot, boolean sendPacket) {
        return loadScene(planeId, floorId, entryId, pos, rot, sendPacket, true);
    }

    /** Commit a prepared mode exit and its normal scene in one player save, before any scene packet. */
    public synchronized boolean loadSceneAndSave(int planeId, int floorId, int entryId, Position pos, Position rot) {
        var previousScene = this.scene;
        int previousPlane = this.planeId, previousFloor = this.floorId, previousEntry = this.entryId, previousWorld = this.worldId;
        var previousPos = this.getPos().clone(); var previousRot = this.getRot().clone();
        var entityIds = new IdentityHashMap<GameAvatar, Integer>();
        for (var avatar : this.getAvatars().getAvatars().values()) entityIds.put(avatar, avatar.getEntityId());
        boolean committed = false;
        try {
            if (!loadScene(planeId, floorId, entryId, pos, rot, false, false)) return false;
            this.save();
            committed = true;
            return true;
        } finally {
            if (!committed) {
                this.scene = previousScene;
                this.planeId = previousPlane; this.floorId = previousFloor; this.entryId = previousEntry; this.worldId = previousWorld;
                this.getPos().set(previousPos); this.getRot().set(previousRot);
                if (previousScene != null) previousScene.setEntryId(previousEntry);
                entityIds.forEach(GameAvatar::setEntityId);
            }
        }
    }

    private boolean loadScene(int planeId, int floorId, int entryId, Position pos, Position rot, boolean sendPacket, boolean persistLocation) {
        // Get maze plane excel
        MazePlaneExcel planeExcel = GameData.getMazePlaneExcelMap().get(planeId);
        if (planeExcel == null) return false;
        
        // Unstuck check
        switch (planeExcel.getPlaneType()) {
            case Challenge:
                if (this.getInstance(ChallengeInstance.class) == null
                        && this.getInstance(ChallengePeakInstance.class) == null
                        && this.getInstance(ChallengeTierceInstance.class) == null
                        && this.getInstance(ChallengeHorizInstance.class) == null) {
                    return enterScene(GameConstants.CHALLENGE_ENTRANCE, 0, false);
                }
                break;
            case Rogue:
                break;
            case TrialActivity:
                if (this.getInstance(TrialInstance.class) == null) {
                    return enterScene(GameConstants.START_ENTRY_ID, 0, false);
                }
                break;
            default:
                break;
        }
        
        // Get scene that we want to enter
        Scene nextScene = null;
        
        if (getScene() != null && getScene().getPlaneId() == planeId && getScene().getFloorId() == floorId
                && getScene().getPlaneType() != PlaneType.Rogue
                // Challenge loaders and actor entities depend on the active phase and lineup.
                && getScene().getPlaneType() != PlaneType.Challenge
                && this.getInstance(ChallengePeakInstance.class) == null) {
            // Don't create a new scene if were already in the one we want to teleport to
            nextScene = this.scene;
        } else {
            nextScene = new Scene(this, planeExcel, floorId);
        }

        // Set world id
        if (planeExcel.getPlaneType() == PlaneType.Town || planeExcel.getPlaneType() == PlaneType.Maze) {
            this.worldId = planeExcel.getWorldID();
        }
        
        // Set world id
        if (planeExcel.getPlaneType() == PlaneType.Town || planeExcel.getPlaneType() == PlaneType.Maze) {
            this.worldId = planeExcel.getWorldID();
        }
        
        // Set player position
        this.getPos().set(pos);
        this.getRot().set(rot);

        // Save if scene has changed
        if (this.planeId != planeId || this.floorId != floorId || this.entryId != entryId) {
            this.planeId = planeId;
            this.floorId = floorId;
            this.entryId = entryId;
            if (persistLocation) this.save();
        }
        
        // Set player scene
        this.scene = nextScene;
        this.scene.setEntryId(entryId);
        
        // Send packet
        if (sendPacket) {
            this.getSession().send(CmdId.SyncServerSceneChangeNotify);
            this.getSession().send(new PacketEnterSceneByServerScNotify(this));
            emu.lunarcore.server.game.ClientLuaToolkit.scheduleGuideBoardSyncForScene(this.getSession(), planeId, floorId);
        }
        
        // Done, return success
        return true;
    }
    
    public boolean loadScene(Location location, boolean sendPacket) {
        return loadScene(location.getPlaneId(), location.getFloorId(), location.getEntryId(), location.getPos(), location.getRot(), sendPacket);
    }
    
    public void setAssistAvatars(RepeatedInt avatars) {
        // Check size
        if (avatars.length() > 3) {
            return;
        }
        
        // Clear
        this.getAssistAvatars().clear();
        
        // Parse list from proto
        for (int id : avatars) {
            GameAvatar avatar = this.getAvatarById(id);
            if (avatar == null) continue;
            
            this.getAssistAvatars().add(avatar.getId());
        }
        
        // Save player
        this.save();
    }
    
    public void setDisplayAvatars(RepeatedMessage<DisplayAvatar> avatars) {
        // Check size
        if (avatars.length() > 5) {
            return;
        }
        
        // Clear
        this.getDisplayAvatars().clear();
        
        // Parse list from proto
        for (int i = 0; i < avatars.length(); i++) {
            var info = avatars.get(i);
            
            if (info.getAvatarId() > 0) {
                GameAvatar avatar = this.getAvatarById(info.getAvatarId());
                if (avatar == null) continue;
                
                this.getDisplayAvatars().add(avatar.getId());
            } else {
                this.getDisplayAvatars().add(null);
            }
        }
        
        // Save player
        this.save();
    }

    public void sendMessage(String message) {
        var msg = new ChatMessage(GameConstants.SERVER_CONSOLE_UID, this.getUid(), message);
        this.getChatManager().addChatMessage(msg);
    }

    public void sendPacket(BasePacket packet) {
        if (this.isOnline()) {
            this.getSession().send(packet);
        }
    }
    
    public void onTick(long timestamp, long delta) {
        // Update stamina
        this.updateStamina(timestamp);
        // Do not allocate/load GridFight for players who have never opened it.
        if (this.gridFightManager != null) this.gridFightManager.onTick(timestamp);
        // Scene update
        if (this.getScene() != null) {
            this.getScene().onTick(timestamp, delta);
        }
    }
    
    public void onLogin() {
        // Set up lineup manager
        this.getLineupManager().setPlayer(this);

        // Load avatars and inventory first
        this.getAvatars().loadFromDatabase();
        this.getInventory().loadFromDatabase();
        this.getLineupManager().loadFromDatabase();
        this.getFriendList().loadFromDatabase();
        this.getMailbox().loadFromDatabase();
        this.getChallengeManager().loadFromDatabase();
        if (this.challengeTierceProgress != null)
            emu.lunarcore.game.challenge.tierce.ChallengeTierceRewards.recover(this);
        if (this.rogueProgress != null)
            emu.lunarcore.game.rogue.RogueImmersionService.recover(this);
        
        // Load unlockables
        this.loadUnlocksFromDatabase();
        
        // Update stamina
        this.updateStamina(System.currentTimeMillis());

        // Set default world id if we don't have it
        if (this.worldId == 0) {
            this.worldId = GameConstants.DEFAULT_WORLD_ID;
        }
        
        // Set default world id if we don't have it
        if (this.worldId == 0) {
            this.worldId = GameConstants.DEFAULT_WORLD_ID;
        }
        
        // Rebind a valid saved Peak run before constructing its challenge scene.
        this.getChallengePeakManager().restoreBeforeScene();
        if (this.challengeTierceProgress != null) this.getChallengeTierceManager().restoreBeforeScene();
        if (this.challengeHorizProgress != null) this.getChallengeHorizManager().restoreBeforeScene();
        if (this.rogueProgress != null) this.getRogueManager().restoreBeforeScene();
        if (this.rogueTournProgress != null) this.getRogueTournManager().restore();
        if (this.gridFightProgress != null) this.getGridFightManager().restoreBeforeScene();

        // A suspended/unsupported run keeps its progress, but cannot load an unbound Rogue floor.
        MazePlaneExcel planeExcel = GameData.getMazePlaneExcelMap().get(planeId);
        if (planeExcel == null || planeExcel.getPlaneType().getVal() >= PlaneType.Raid.getVal()
                || (planeExcel.getPlaneType() == PlaneType.Rogue && this.getInstance() == null)) {
            this.resetPosition();
        }
        
        // Load into saved scene (should happen after everything else loads)
        this.loadScene(planeId, floorId, entryId, this.getPos(), this.getRot(), false);
        
        // Reset position to starting scene in case we couldn't load the scene
        if (this.getScene() == null) {
            this.enterScene(GameConstants.START_ENTRY_ID, 0, false);
        }
        
        // Make sure the current lineup's leader exists
        var lineup = this.getCurrentLineup();
        if (lineup.size() == 0) {
            lineup.getAvatars().add(GameConstants.TRAILBLAZER_AVATAR_ID);
            lineup.setLeader(0);
            lineup.save();
        } else if (lineup.getLeader() >= lineup.size()) {
            lineup.setLeader(0);
            lineup.save();
        }
        
        // Sanity check lineup to prevent the player from getting stuck in a loading screen if they loaded into the game with an avatar that had 0 hp
        var leader = this.getCurrentLeaderAvatar();
        if (leader != null && leader.getCurrentHp(this.getCurrentLineup()) <= 0) {
            leader.setCurrentHp(this.getCurrentLineup(), 2000);
            leader.save();
        }
        
        // Send welcome mail after we load managers from the database
        if (this.isNew) {
            this.getMailbox().sendWelcomeMail();
        }
        
        // Set logged in flag
        this.lastActiveTime = System.currentTimeMillis() / 1000;
        this.loggedIn = true;
        // this.getMissionManager().onLogin();
    }

    public void onLogout() {
        this.loggedIn = false;
        this.lastActiveTime = System.currentTimeMillis() / 1000;
        if (this.rogueManager != null) this.rogueManager.saveRun();
        if (this.challengeTierceManager != null) this.challengeTierceManager.onLogout();
        if (this.challengeHorizManager != null) this.challengeHorizManager.onLogout();
        if (this.rogueTournManager != null) this.rogueTournManager.saveRun();
        if (this.gridFightManager != null) this.gridFightManager.persist();
    }
    
    // Database

    public void save() {
        if (this.uid <= 0) {
            LunarCore.getLogger().error("Tried to save a player object without a uid!");
            return;
        }

        LunarCore.getGameDatabase().save(this);
    }
    
    public void delete() {
        // Close session first
        if (this.getSession() != null) {
            this.getSession().close();
        }
        
        // Cache filter object so we can reuse it for our delete queries
        var filter = Filters.eq("ownerUid", uid);
        var datastore = LunarCore.getGameDatabase().getDatastore();
        
        // Delete data from collections
        datastore.getCollection(GameAvatar.class).deleteMany(filter);
        datastore.getCollection(ChallengeHistory.class).deleteMany(filter);
        datastore.getCollection(ChallengeGroupReward.class).deleteMany(filter);
        datastore.getCollection(AvatarMultiPath.class).deleteMany(filter);
        datastore.getCollection(GameItem.class).deleteMany(filter);
        datastore.getCollection(PlayerLineup.class).deleteMany(filter);
        datastore.getCollection(PlayerExtraLineup.class).deleteMany(filter);
        datastore.getCollection(Mail.class).deleteMany(filter);
        datastore.getCollection(PlayerUnlockData.class).deleteOne(filter);
        
        // Delete friendships
        datastore.getCollection(Friendship.class).deleteMany(Filters.or(Filters.eq("ownerUid", uid), Filters.eq("friendUid", uid)));
        
        // Delete the player last
        LunarCore.getGameDatabase().delete(this);
    }
    
    private void loadUnlocksFromDatabase() {
        this.unlocks = LunarCore.getGameDatabase().getObjectByField(PlayerUnlockData.class, "ownerUid", this.getUid());
        
        if (this.unlocks == null) {
            this.unlocks = new PlayerUnlockData(this);
        } else {
            this.unlocks.setOwner(this);
        }
    }
    
    // Player sync
    
    public void onSync(PlayerSyncScNotify proto) {
        proto.setBasicInfo(this.toProto());
    }
    
    // Protobuf serialization
    
    public PlayerBasicInfo toProto() {
        var proto = PlayerBasicInfo.newInstance()
                .setNickname(this.getName())
                .setLevel(this.getLevel())
                .setExp(this.getDisplayExp())
                .setWorldLevel(this.getWorldLevel())
                .setScoin(this.getScoin())
                .setHcoin(this.getHcoin())
                .setMcoin(this.getMcoin())
                .setStamina(this.getStamina());
        
        return proto;
    }
    
    public PlayerMocDisplayInfo getMocDisplayInfo() {
        // todo: get from DB
        var mocDisplayInfo = PlayerMocDisplayInfo.newInstance()
            .setFloorNum(12)
            .setStarCount(36)
            .setSeasonId(21)
            .setInt1(1015); // from pcap
        
        return mocDisplayInfo;
    }

    public PlayerDisplayInfo getDisplayInfo() {
        var playerDisplayInfo = PlayerDisplayInfo.newInstance()
            .setBookCount(200) // idk how to get their amount
            .setPhonographCount(60) // same with this field
            .setAchievementCount(GameData.getQuestExcelMap().size()) // todo: set it to max amount of achievements in excel
            .setInt2(1608)
            .setSuWorld(8) // todo: get from DB
            .setMocDisplayInfo(this.getMocDisplayInfo());
        
        if (this.isOnline()) {
            playerDisplayInfo.setCharacterCount(this.getAvatars().getAvatarCount());
            playerDisplayInfo.setLightconeCount(this.getInventory().getTab(InventoryTabType.EQUIPMENT).getSize());
        }
        
        return playerDisplayInfo;
    }
    
    public PlayerDetailInfo toDetailInfo() {
        var proto = PlayerDetailInfo.newInstance()
                .setUid(this.getUid())
                .setNickname(this.getName())
                .setSignature(this.getSignature())
                .setLevel(this.getLevel())
                .setWorldLevel(this.getWorldLevel())
                .setPlatformType(PlatformType.PC)
                .setHeadIcon(this.getHeadIcon())
                .setShowDisplayAvatars(false)
                .setHeadIcon(this.getHeadIcon());
        
        proto.getMutableRecordInfo().getMutableCollectionInfo();
        proto.getMutableDisplaySettings();
        proto.getMutableHeadIconFrameInfo();
        proto.getMutablePlayerOutfitData();
        proto.getMutableChallengeDetail()
            .getMutableUnkInfo()
            .getMutableUnkInfo()
            .getMutableUnkInfo();
        
        proto.setUnkDetail("");
        
        for (int i = 0; i < this.getAssistAvatars().size(); i++) {
            ObjectId objectId = this.getAssistAvatars().get(i);
            
            GameAvatar avatar = this.getAvatarById(objectId);
            if (avatar == null && this.getSession() == null) {
                avatar = this.getAvatars().loadAvatarByObjectId(objectId);
            }
            
            if (avatar == null) continue;
            
            var info = avatar.toDisplayAvatarProto();
            info.setPos(i);
            
            proto.addAssistAvatarList(info);
        }
        
        for (int i = 0; i < this.getDisplayAvatars().size(); i++) {
            ObjectId objectId = this.getDisplayAvatars().get(i);
            if (objectId == null) continue;
            
            GameAvatar avatar = this.getAvatarById(objectId);
            if (avatar == null && this.getSession() == null) {
                avatar = this.getAvatars().loadAvatarByObjectId(objectId);
            }
            
            if (avatar == null) continue;
            
            var info = avatar.toDisplayAvatarProto();
            info.setPos(i);
            
            proto.addDisplayAvatarList(info);
        }
        
        return proto;
    }
    
    public PlayerSimpleInfo toSimpleInfo() {
        var proto = PlayerSimpleInfo.newInstance()
                .setUid(this.getUid())
                .setNickname(this.getName())
                .setSignature(this.getSignature())
                .setLevel(this.getLevel())
                .setChatBubble(this.getChatBubble())
                .setOnlineStatus(this.isOnline() ? FriendOnlineStatus.FRIEND_ONLINE_STATUS_ONLINE : FriendOnlineStatus.FRIEND_ONLINE_STATUS_OFFLINE)
                .setPlatform(PlatformType.PC)
                .setLogoutTime(this.getLastActiveTime())
                .setHeadIcon(this.getHeadIcon());
        
        for (int i = 0; i < this.getAssistAvatars().size(); i++) {
            ObjectId objectId = this.getAssistAvatars().get(i);
            
            GameAvatar avatar = this.getAvatarById(objectId);
            if (avatar == null && this.getSession() == null) {
                avatar = this.getAvatars().loadAvatarByObjectId(objectId);
            }
            
            if (avatar == null) continue;
            
            var info = avatar.toAssistSimpleProto();
            info.setPos(i);
            
            proto.addAssistInfoList(info);
        }
        
        return proto;
    }
    
    public BoardDataSync toBoardData() {
        var proto = BoardDataSync.newInstance()
                .setSignature(this.getSignature() != null ? this.getSignature() : "");
        
        for (int id : this.getUnlocks().getHeadIcons()) {
            if (!PlayerUnlockData.isValidHeadIcon(id)) continue;
            proto.addUnlockedHeadIconList(HeadIcon.newInstance().setId(id));
        }
        
        int frameId = this.getHeadIconFrame();
        proto.setHeadIconFrameInfo(NativeHeadFrame4752.selectedFrameInfo(frameId, GameData.getItemExcelMap()));
        if (frameId != 0 && !this.getUnlocks().getHeadIconFrames().contains(frameId)) {
            LunarCore.getLogger().warn("Selected head frame {} is absent from legacy ownership; keeping selection without granting ownership",
                    Integer.toUnsignedString(frameId));
        }
        
        return proto;
    }
}
