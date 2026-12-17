package emu.lunarcore.game.gacha;

import java.util.ArrayList;
import java.util.List;

import dev.morphia.annotations.Entity;
import emu.lunarcore.GameConstants;
import emu.lunarcore.game.avatar.GameAvatar;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.GachaCeilingAvatarOuterClass.GachaCeilingAvatar;
import emu.lunarcore.proto.GachaCeilingOuterClass.GachaCeiling;
import lombok.Getter;
import lombok.Setter;

@Getter @Entity(useDiscriminator = false)
public class PlayerGachaInfo {
    private PlayerGachaBannerInfo standardBanner;
    private PlayerGachaBannerInfo eventCharacterBanner;
    private PlayerGachaBannerInfo eventWeaponBanner;
    private PlayerGachaBannerInfo newbieBanner;
    private PlayerGachaBannerInfo collabCharacterBanner;
    private PlayerGachaBannerInfo collabWeaponBanner;
    
    private int ceilingNum;
    @Setter private boolean ceilingClaimed;
    private int newbiePulls;
    @Setter private boolean newbieFiveStarClaimed;
    /** Custom 7-character non-featured 5-star loss pool (星縁の誘い / Celestial Invitation). */
    @Setter private List<Integer> customLossPool;
    /** Optional per-player custom 5-star Avatar pickup ID (works on Standard 1001 & AvatarUp 2001/2002). */
    @Setter private int customPickupAvatarId;
    /** Optional per-player custom 5-star Light Cone pickup ID (works on Standard 1001 & WeaponUp 3001/3002). */
    @Setter private int customPickupWeaponId;
    /** Custom pickup rate (1-100, default 50). Stored as 0 on legacy records and treated as 50. */
    private int customPickupRate;

    public PlayerGachaInfo() {
        this.standardBanner = new PlayerGachaBannerInfo();
        this.eventCharacterBanner = new PlayerGachaBannerInfo();
        this.eventWeaponBanner = new PlayerGachaBannerInfo();
        this.newbieBanner = new PlayerGachaBannerInfo();
        this.collabCharacterBanner = new PlayerGachaBannerInfo();
        this.collabWeaponBanner = new PlayerGachaBannerInfo();
    }
    
    public void addCeilingNum(int amount) {
        this.ceilingNum = Math.min(ceilingNum + amount, GameConstants.GACHA_CEILING_MAX);
    }

    public void addNewbiePulls(int amount) {
        this.newbiePulls = Math.min(this.newbiePulls + amount, 50);
    }

    public int getEffectiveCustomPickupRate() {
        return (this.customPickupRate >= 1 && this.customPickupRate <= 100) ? this.customPickupRate : 50;
    }

    public void setCustomPickupRate(int rate) {
        this.customPickupRate = Math.max(1, Math.min(100, rate));
    }

    public void clearCustomPickup() {
        this.customPickupAvatarId = 0;
        this.customPickupWeaponId = 0;
    }

    public void resetNewbieAndPity() {
        this.newbiePulls = 0;
        this.newbieFiveStarClaimed = false;
        for (GachaType type : GachaType.values()) {
            PlayerGachaBannerInfo info = getBannerInfo(type);
            if (info != null) {
                info.setPity5(0);
                info.setPity4(0);
                info.setFailedFeaturedItemPulls(0);
            }
        }
    }

    public List<Integer> getCustomLossPool() {
        if (this.customLossPool == null) {
            this.customLossPool = new ArrayList<>();
        }
        return this.customLossPool;
    }

    public PlayerGachaBannerInfo getBannerInfo(GachaType type) {
        if (type == GachaType.AvatarUp) {
            if (this.eventCharacterBanner == null) this.eventCharacterBanner = new PlayerGachaBannerInfo();
            return this.eventCharacterBanner;
        } else if (type == GachaType.WeaponUp) {
            if (this.eventWeaponBanner == null) this.eventWeaponBanner = new PlayerGachaBannerInfo();
            return this.eventWeaponBanner;
        } else if (type == GachaType.CollaborationAvatarUp) {
            if (this.collabCharacterBanner == null) this.collabCharacterBanner = new PlayerGachaBannerInfo();
            return this.collabCharacterBanner;
        } else if (type == GachaType.CollaborationWeaponUp) {
            if (this.collabWeaponBanner == null) this.collabWeaponBanner = new PlayerGachaBannerInfo();
            return this.collabWeaponBanner;
        } else if (type == GachaType.Newbie) {
            if (this.newbieBanner == null) {
                this.newbieBanner = new PlayerGachaBannerInfo();
            }
            return this.newbieBanner;
        }

        if (this.standardBanner == null) this.standardBanner = new PlayerGachaBannerInfo();
        return this.standardBanner;
    }
    
    public GachaCeiling toGachaCeiling(Player player) {
        var proto = GachaCeiling.newInstance()
                .setIsClaimed(this.isCeilingClaimed())
                .setCeilingNum(this.getCeilingNum());
        
        // Gacha ceiling avatars are the avatars that we can pick
        var ceilingAvatars = player.getServer().getGachaService().getYellowAvatars();
        for (int i = 0; i < ceilingAvatars.length; i++) {
            int avatarId = ceilingAvatars[i];
            int repeatedCount = 0; // Eidolon count
            
            GameAvatar avatar = player.getAvatarById(avatarId);
            if (avatar != null) {
                repeatedCount = avatar.getRank();
            }
            
            var ceilingAvatar = GachaCeilingAvatar.newInstance()
                .setRepeatedCnt(repeatedCount)
                .setAvatarId(avatarId);
            
            proto.addAvatarList(ceilingAvatar);
        }
        
        return proto;
    }
}
