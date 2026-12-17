package emu.lunarcore.game.challenge;

import dev.morphia.annotations.Entity;
import emu.lunarcore.LunarCore;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.ChallengeExcel;
import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.player.PlayerGameInstance;
import emu.lunarcore.game.scene.Scene;
import emu.lunarcore.game.scene.entity.EntityMonster;
import emu.lunarcore.proto.BattleEndReasonOuterClass.BattleEndReason;
import emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus;
import emu.lunarcore.proto.BattleStatisticsOuterClass.BattleStatistics;
import emu.lunarcore.proto.BattleTargetListOuterClass.BattleTargetList;
import emu.lunarcore.proto.ChallengeInfoOuterClass.ChallengeInfo;
import emu.lunarcore.proto.ChallengeStatusOuterClass.ChallengeStatus;
import emu.lunarcore.proto.ExtraLineupTypeOuterClass.ExtraLineupType;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.send.PacketChallengeLineupNotify;
import emu.lunarcore.server.packet.send.PacketChallengeSettleNotify;
import emu.lunarcore.server.packet.send.PacketChallengeBossPhaseSettleNotify;
import emu.lunarcore.server.packet.send.PacketEnterSceneByServerScNotify;
import emu.lunarcore.server.packet.send.PacketSyncLineupNotify;
import emu.lunarcore.util.Position;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import lombok.Getter;
import lombok.Setter;

@Getter @Entity(useDiscriminator = false)
public class ChallengeInstance extends PlayerGameInstance {
    private transient ChallengeExcel excel;
    private Position startPos;
    private Position startRot;
    
    private int challengeId;
    private int currentStage;
    private int currentExtraLineup;
    private int status;
    private boolean hasAvatarDied;
    private boolean bossPhaseReady;
    private int phaseStartRounds;
    private boolean phaseStartHadDeath;
    
    @Setter private int savedMp;
    @Setter private int roundsLeft;
    @Setter private int stars;
    @Setter private int scoreStage1;
    @Setter private int scoreStage2;
    
    private IntList buffs;
    
    @Deprecated // Morphia only
    public ChallengeInstance() {}

    public ChallengeInstance(Player player, ChallengeExcel excel) {
        this.setPlayer(player);
        this.excel = excel;
        this.challengeId = excel.getId();
        this.startPos = new Position();
        this.startRot = new Position();
        this.currentStage = 1;
        this.roundsLeft = excel.getChallengeCountDown();
        this.phaseStartRounds = this.roundsLeft;
        this.setStatus(ChallengeStatus.CHALLENGE_DOING);
        this.setCurrentExtraLineup(ExtraLineupType.LINEUP_CHALLENGE);
    }
    
    private Scene getScene() {
        return this.getPlayer().getScene();
    }
    
    public ChallengeType getType() {
        return this.getExcel().getType();
    }
    
    public boolean isStory() {
        return this.excel.isStory();
    }
    
    private void setStatus(ChallengeStatus status) {
        this.status = status.getNumber();
    }
    
    private void setCurrentExtraLineup(ExtraLineupType type) {
        this.currentExtraLineup = type.getNumber();
    }
    
    private int getRoundsElapsed() {
        return getExcel().getChallengeCountDown() - this.roundsLeft;
    }
    
    public int getTotalScore() {
        return Math.addExact(this.scoreStage1, this.scoreStage2);
    }

    public boolean isWin() {
        return status == ChallengeStatus.CHALLENGE_FINISH_VALUE;
    }
    
    public void addBuff(int buff) {
        // Add story buffs
        if (buffs == null) {
            buffs = new IntArrayList();
        }
        
        buffs.add(buff);
    }
    
    // Battle events
    
    @Override
    public void onBattleStart(Battle battle) {
        // Set cycle limit
        battle.setRoundsLimit(this.getRoundsLeft());
        
        // Apply stage MazeBuff (e.g. Memory of Chaos Turbulence, Pure Fiction / AS base buff)
        if (this.getExcel().getMazeBuffID() != 0) {
            battle.addBuff(this.getExcel().getMazeBuffID());
        }

        // Add selected phase buffs (Pure Fiction / Apocalyptic Shadow)
        if (this.getBuffs() != null && this.getCurrentStage() - 1 < this.getBuffs().size()) {
            int buffId = this.getBuffs().getInt(this.getCurrentStage() - 1);
            if (buffId != 0) {
                battle.addBuff(buffId);
            }
        }
        
        // Add story battle targets
        if (this.getExcel().getType() == ChallengeType.STORY) {
            // Add base score counter
            // Native FantasticStory continuous-wave score container, pinned M7H.
            battle.addBattleTarget(1, 10003, this.getTotalScore());
            // Add battle targets from story excel
            for (int id : getExcel().getStoryExcel().getBattleTargetID()) {
                battle.addBattleTarget(5, id, this.getTotalScore());
            }
        } else if (this.getExcel().getType() == ChallengeType.BOSS) {
            // Remaining action count
            battle.addBattleTarget(1, 90004, 0);
            battle.addBattleTarget(1, 90005, 0);
        }
    }
    
    @Override
    public void onBattleFinish(Battle battle, BattleEndStatus result, BattleStatistics stats) {
        if (this.status != ChallengeStatus.CHALLENGE_DOING_VALUE || bossPhaseReady) return;
        // A retreat never overwrites an already earned score. Native PF reports cumulative score.
        if (this.isStory() && (result == BattleEndStatus.BATTLE_END_WIN || result == BattleEndStatus.BATTLE_END_LOSE)) {
            long other = currentStage == 1 ? scoreStage2 : scoreStage1;
            long score = Math.max(0L, Integer.toUnsignedLong(stats.getChallengeScore()) - other);
            if (!recordStageScore(score)) return;
        }
        if (this.getType() == ChallengeType.BOSS
                && (result == BattleEndStatus.BATTLE_END_WIN || result == BattleEndStatus.BATTLE_END_LOSE)) {
            if (!recordStageScore(calculateBossScore(stats))) return;
        }
        
        // Handle result
        switch (result) {
            case BATTLE_END_WIN:
                // Check if any avatar in the lineup has died
                battle.getLineup().forEachAvatar(avatar -> {
                    if (avatar.getCurrentHp(battle.getLineup()) <= 0) {
                        hasAvatarDied = true;
                    }
                });
                
                // Get monster count in stage
                long monsters = getPlayer().getScene().getEntities().values().stream().filter(e -> e instanceof EntityMonster).count();
                
                // Calculate rounds left
                if (this.getType() == ChallengeType.MEMORY) {
                    this.roundsLeft = Math.min(Math.max(this.roundsLeft - stats.getRoundCnt(), 1), this.roundsLeft);
                }
                if (monsters == 0) {
                    if (this.getType() == ChallengeType.BOSS) this.finishBossPhase(stats);
                    else this.advanceStage();
                }
                
                // Set saved technique points (This will be restored if the player resets the challenge)
                this.savedMp = getPlayer().getCurrentLineup().getMp();
                break;
            case BATTLE_END_QUIT:
                // Reset technique points and move back to start position
                var lineup = getPlayer().getCurrentLineup();
                lineup.setMp(this.savedMp);
                getPlayer().moveTo(this.getStartPos(), this.getStartRot());
                getPlayer().sendPacket(new PacketSyncLineupNotify(lineup));
                break;
            default:
                // Determine challenge result
                if (this.getType() == ChallengeType.BOSS && result == BattleEndStatus.BATTLE_END_LOSE) {
                    this.finishBossPhase(stats);
                } else if (this.isStory() && result == BattleEndStatus.BATTLE_END_LOSE) {
                    this.advanceStage();
                } else {
                    // Fail challenge
                    this.setStatus(ChallengeStatus.CHALLENGE_FAILED);
                    if (this.getType() == ChallengeType.BOSS)
                        getPlayer().sendPacket(new PacketChallengeBossPhaseSettleNotify(this, null));
                    // Send challenge result data
                    getPlayer().sendPacket(new PacketChallengeSettleNotify(this));
                }
                break;
        }
    }

    /** Native protobuf maps have last-key-wins semantics; do not double count duplicate entries. */
    public static BattleTargetList bossTargets(BattleStatistics stats) {
        BattleTargetList targets = null;
        for (var entry : stats.getBattleTargetInfo()) if (entry.getKey() == 1) targets = entry.getValue();
        return targets;
    }

    public static long calculateBossScore(BattleStatistics stats) {
        long score = 0;
        var targets = bossTargets(stats);
        if (targets != null)
            for (var target : targets.getBattleTargetList()) score += Integer.toUnsignedLong(target.getProgress());
        return score;
    }

    private boolean recordStageScore(long score) {
        int other = currentStage == 1 ? scoreStage2 : scoreStage1;
        if (score < 0 || score > Integer.MAX_VALUE - (long) other) {
            this.setStatus(ChallengeStatus.CHALLENGE_FAILED);
            if (getType() == ChallengeType.BOSS)
                getPlayer().sendPacket(new PacketChallengeBossPhaseSettleNotify(this, null));
            getPlayer().sendPacket(new PacketChallengeSettleNotify(this));
            return false;
        }
        if (currentStage == 1) scoreStage1 = (int) score;
        else scoreStage2 = (int) score;
        return true;
    }

    private void finishBossPhase(BattleStatistics stats) {
        if (currentStage >= excel.getStageNum()) {
            this.setStatus(ChallengeStatus.CHALLENGE_FINISH);
            this.stars = calculateStars();
            getPlayer().getChallengeManager().addBossHistory(this);
        } else {
            // Keep this half and its score intact until the client explicitly enters phase two.
            this.bossPhaseReady = true;
        }
        getPlayer().sendPacket(new PacketChallengeBossPhaseSettleNotify(this, bossTargets(stats)));
        if (isWin()) getPlayer().sendPacket(new PacketChallengeSettleNotify(this));
    }

    public boolean enterNextBossPhase() {
        if (getType() != ChallengeType.BOSS || !bossPhaseReady || currentStage >= excel.getStageNum()
                || status != ChallengeStatus.CHALLENGE_DOING_VALUE || getPlayer().isInBattle()) return false;
        if (!enterPhaseScene(currentStage + 1)) return false;
        bossPhaseReady = false;
        phaseStartRounds = roundsLeft;
        phaseStartHadDeath = hasAvatarDied;
        return true;
    }

    /** Native restart replays this phase; the other half's earned score remains intact. */
    public boolean restartCurrentPhase() {
        return restartPartialPhase(currentStage, 0);
    }

    public boolean restartPartialPhase(int stage, int buff) {
        if (stage < 1 || stage > currentStage || stage > excel.getStageNum()) return false;
        if (getPlayer().isInBattle()) getPlayer().forceQuitBattle();
        if (!enterPhaseScene(stage)) return false;
        var lineup = getPlayer().getCurrentLineup();
        lineup.forEachAvatar(avatar -> {
            avatar.setCurrentHp(lineup, 10000);
            avatar.setCurrentSp(lineup, avatar.getMaxSp() / 2);
        });
        lineup.setMp(lineup.getMaxMp());
        savedMp = lineup.getMp();
        roundsLeft = stage == 1 ? excel.getChallengeCountDown() : phaseStartRounds;
        hasAvatarDied = stage != 1 && phaseStartHadDeath;
        if (currentStage == 1) { scoreStage1 = 0; scoreStage2 = 0; }
        else scoreStage2 = 0;
        if (buff != 0 && buffs != null && buffs.size() >= stage) buffs.set(stage - 1, buff);
        stars = 0;
        bossPhaseReady = false;
        setStatus(ChallengeStatus.CHALLENGE_DOING);
        getPlayer().sendPacket(new PacketSyncLineupNotify(lineup));
        return true;
    }

    private boolean enterPhaseScene(int stage) {
        int previousStage = currentStage;
        int previousLineup = currentExtraLineup;
        var previousScene = getScene();
        currentStage = stage;
        currentExtraLineup = stage == 1 ? ExtraLineupType.LINEUP_CHALLENGE_VALUE : ExtraLineupType.LINEUP_CHALLENGE_2_VALUE;
        getPlayer().getLineupManager().setCurrentExtraLineup(currentExtraLineup, false);
        int entry = stage == 2 && excel.getMapEntranceID2() != 0 ? excel.getMapEntranceID2() : excel.getMapEntranceID();
        if (!getPlayer().enterScene(entry, 0, false)) {
            currentStage = previousStage;
            currentExtraLineup = previousLineup;
            getPlayer().getLineupManager().setCurrentExtraLineup(previousLineup, false);
            return false;
        }
        if (getScene() == previousScene) reloadCurrentStageEntities();
        startPos.set(getPlayer().getPos());
        startRot.set(getPlayer().getRot());
        savedMp = getPlayer().getCurrentLineup().getMp();
        getPlayer().sendPacket(new PacketChallengeLineupNotify(currentExtraLineup));
        getPlayer().sendPacket(new PacketSyncLineupNotify(getPlayer().getCurrentLineup()));
        return true;
    }

    public void reloadCurrentStageEntities() {
        var entities = new java.util.ArrayList<>(getScene().getEntities().values());
        for (var entity : entities) {
            if (entity instanceof EntityMonster && (entity.getGroupId() == excel.getMazeGroupID1()
                    || entity.getGroupId() == excel.getMazeGroupID2())) getScene().removeEntity(entity);
        }
        getScene().loadGroup(currentStage == 1 ? excel.getMazeGroupID1() : excel.getMazeGroupID2());
    }
    
    // Challenge logic
    
    private void advanceStage() {
        // Progress to the next stage
        if (this.currentStage >= excel.getStageNum()) {
            // Last stage
            this.setStatus(ChallengeStatus.CHALLENGE_FINISH);
            this.stars = this.calculateStars();
            // Save history
            if (this.getType() == ChallengeType.STORY) getPlayer().getChallengeManager().addStoryHistory(this);
            else getPlayer().getChallengeManager().addHistory(this.getChallengeId(), this.getStars(), this.getTotalScore(), false);
            // Send challenge result data
            getPlayer().sendPacket(new PacketChallengeSettleNotify(this));
        } else {
            // The phase's entrance/anchor and actor set may differ even on the same floor.
            if (!enterPhaseScene(this.currentStage + 1)) {
                LunarCore.getLogger().warn("Challenge phase entry failed challenge={} stage={} next_entry={}",
                        challengeId, currentStage + 1, excel.getMapEntranceID2());
                this.setStatus(ChallengeStatus.CHALLENGE_FAILED);
                getPlayer().sendPacket(new PacketChallengeSettleNotify(this));
                return;
            }
            this.phaseStartRounds = roundsLeft;
            this.phaseStartHadDeath = hasAvatarDied;
            getPlayer().getSession().send(CmdId.SyncServerSceneChangeNotify);
            getPlayer().getSession().send(new PacketEnterSceneByServerScNotify(this.getPlayer()));
            LunarCore.getLogger().info("Challenge phase entered challenge={} phase={} entry={} avatars={} monsters={}",
                    challengeId, currentStage, getPlayer().getEntryId(), getPlayer().getCurrentLineup().size(),
                    getScene().getEntities().values().stream().filter(e -> e instanceof EntityMonster).count());
        }
    }

    public void onUpdate() {
        // End challenge if its done
        if (status != ChallengeStatus.CHALLENGE_DOING_VALUE) {
            getPlayer().setInstance(null);
        }
    }
    
    public int calculateStars() {
        int[] targets = getExcel().getChallengeTargetID();
        int stars = 0;
        
        for (int i = 0; i < targets.length; i++) {
            var target = GameData.getChallengeTargetExcelMap().get(targets[i]);
            if (target == null) continue;
            
            switch (target.getChallengeTargetType()) {
                case ROUNDS_LEFT:
                    if (this.getRoundsLeft() >= target.getChallengeTargetParam1()) {
                        stars += (1 << i);
                    }
                    break;
                case DEAD_AVATAR:
                    if (!this.hasAvatarDied) {
                        stars += (1 << i);
                    }
                    break;
                case TOTAL_SCORE:
                    if (this.getTotalScore() >= target.getChallengeTargetParam1()) {
                        stars += (1 << i);
                    }
                    break;
                default:
                    break;
            }
        }
        
        return Math.min(stars, 7);
    }
    
    public ChallengeInfo toProto() {
        var proto = ChallengeInfo.newInstance()
                .setChallengeId(this.getExcel().getId())
                .setStatusValue(this.getStatus())
                .setScore(this.getScoreStage1())
                .setScoreTwo(this.getScoreStage2())
                .setRoundCount(this.getRoundsElapsed())
                .setExtraLineupTypeValue(this.getCurrentExtraLineup());

        switch (this.getType()) {
            case STORY -> {
                if (this.getBuffs() != null) {
                    // Native PF consumers index by half (stage - 1), including zero-valued slots.
                    for (int buffId : this.getBuffs())
                        proto.getMutableExtInfo().getMutableCurStoryBuffs().addBuffList(buffId);
                }
            }
            case BOSS -> {
                if (this.getBuffs() != null) {
                    for (int buffId : this.getBuffs())
                        proto.getMutableExtInfo().getMutableCurBossBuffs().addBuffList(buffId);
                }
            }
            default -> {
                // Nothing
            }
        }
        
        return proto;
    }
    
    @Override
    public void onLeave() {
        
    }
}
