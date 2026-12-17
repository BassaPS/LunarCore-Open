package emu.lunarcore.game.challenge;

import org.bson.types.ObjectId;

import dev.morphia.annotations.Entity;
import dev.morphia.annotations.Id;
import dev.morphia.annotations.Indexed;
import emu.lunarcore.LunarCore;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.ChallengeOuterClass.Challenge;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
@Entity(value = "challenge", useDiscriminator = false)
public class ChallengeHistory {
    @Id
    private ObjectId id;
    
    @Indexed
    private int ownerUid;
    
    private int challengeId;
    private int groupId;
    private int takenReward;
    private int stars;
    private int score;
    
    @Setter(AccessLevel.NONE)
    private ChallengeExtraHistory extraData;
    
    @Deprecated // Morphia
    public ChallengeHistory() {}
    
    public ChallengeHistory(Player player, int challengeId) {
        this.ownerUid = player.getUid();
        this.challengeId = challengeId;
    }
    
    public void setStars(int stars) {
        this.stars |= stars & 7;
    }
    
    public int getTotalStars() {
        int total = 0;
        for (int i = 0; i < 3; i++) {
            total += (this.stars & (1 << i)) != 0 ? 1 : 0;
        }
        return total;
    }
    
    public void setScore(int score) {
        this.score = score;
    }
    
    public ChallengeExtraHistory getExtraData() {
        if (this.extraData == null) {
            this.extraData = new ChallengeExtraHistory();
        }
        
        return this.extraData;
    }
    
    public Challenge toProto() {
        var proto = Challenge.newInstance()
                .setChallengeId(this.getChallengeId())
                .setTakenReward(this.getTakenReward())
                .setScore(this.getScore())
                .setStars(this.getStars());
        
        if (this.extraData != null) {
            var excel = GameData.getChallengeExcelMap().get(this.getChallengeId());
            // Old total-only records keep their score. New PF records carry the two
            // native score fields without incorrectly creating the AS union branch.
            if (excel == null || excel.getType() != ChallengeType.STORY) {
                var boss = proto.getMutableExtInfo().getMutableBossInfo();
                boss.getMutableFirstNode().setMaxScore(extraData.getScore1()).setBuffId(extraData.getBuff1());
                boss.getMutableSecondNode().setMaxScore(extraData.getScore2()).setBuffId(extraData.getBuff2());
                if (extraData.isCompleted()) {
                    boss.getMutableFirstNode().setIsWin(true);
                    boss.getMutableSecondNode().setIsWin(true);
                }
            }
            if (extraData.getScore1() > 0 || extraData.getScore2() > 0) proto.setScore(extraData.getScore1());
            proto.setScoreTwo(extraData.getScore2());
        }
        
        return proto;
    }
    
    public void delete() {
        LunarCore.getGameDatabase().delete(this);
    }
    
    public void save() {
        LunarCore.getGameDatabase().save(this);
    }
    
    @Getter @Setter @Entity(useDiscriminator = false)
    public static class ChallengeExtraHistory {
        private int score1;
        private int score2;
        private int buff1;
        private int buff2;
        // Additive: old documents lack this evidence and retain their previous output.
        private boolean completed;
    }
}
