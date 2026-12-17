package emu.lunarcore.game.gacha;

import dev.morphia.annotations.Entity;

@Entity(useDiscriminator = false)
public class PlayerGachaBannerInfo {
    private int pity5 = 0;
    private int pity4 = 0;
    private int failedFeaturedItemPulls = 0;
    private int failedFeatured4Pulls = 0;

    public int getPity5() {
        return pity5;
    }

    public void setPity5(int pity5) {
        this.pity5 = pity5;
    }

    public void addPity5(int amount) {
        this.pity5 += amount;
    }

    public int getPity4() {
        return pity4;
    }

    public void setPity4(int pity4) {
        this.pity4 = pity4;
    }

    public void addPity4(int amount) {
        this.pity4 += amount;
    }

    public int getFailedFeaturedItemPulls() {
        return failedFeaturedItemPulls;
    }

    public void setFailedFeaturedItemPulls(int failedEventCharacterPulls) {
        this.failedFeaturedItemPulls = failedEventCharacterPulls;
    }

    public void addFailedFeaturedItemPulls(int amount) {
        failedFeaturedItemPulls += amount;
    }

    public int getFailedFeatured4Pulls() {
        return failedFeatured4Pulls;
    }

    public void setFailedFeatured4Pulls(int failedFeatured4Pulls) {
        this.failedFeatured4Pulls = failedFeatured4Pulls;
    }

    public void addFailedFeatured4Pulls(int amount) {
        this.failedFeatured4Pulls += amount;
    }
}
