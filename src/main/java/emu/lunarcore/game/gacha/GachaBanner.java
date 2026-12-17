package emu.lunarcore.game.gacha;

import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.GachaInfoOuterClass.GachaInfo;
import lombok.Getter;

@Getter
public class GachaBanner {
    private int id; // Id should match one of the ids in GachaBasicInfo.json
    private GachaType gachaType;
    private int beginTime;
    private int endTime;
    private int[] rateUpItems5;
    private int[] rateUpItems4;
    private int eventChance = 50;

    public GachaBanner createBanner(int id, GachaType gachaType, int beginTime, int endTime, int[] rateUpItems5, int[] rateUpItems4) {
        return createBanner(id, gachaType, beginTime, endTime, rateUpItems5, rateUpItems4, 50);
    }

    public GachaBanner createBanner(int id, GachaType gachaType, int beginTime, int endTime, int[] rateUpItems5, int[] rateUpItems4, int eventChance) {
        this.id = id;
        this.gachaType = gachaType;
        this.beginTime = beginTime;
        this.endTime = endTime;
        this.rateUpItems5 = rateUpItems5;
        this.rateUpItems4 = rateUpItems4;
        this.eventChance = eventChance;
        return this;
    }

    public GachaInfo toProto(GachaService service, Player player) {
        var info = GachaInfo.newInstance()
                .setGachaId(this.getId())
                .setDetailUrl("")
                .setHistoryUrl("");

        if (this.gachaType != GachaType.Normal) {
            info.setBeginTime(this.getBeginTime());
            info.setEndTime(this.getEndTime());
        }
        
        if (this.getId() == 1001 || this.getId() == 4001) {
            if (this.getId() == 1001) {
                info.setGachaCeiling(player.getGachaInfo().toGachaCeiling(player));
                info.addAllUpInfo(service.getPurpleAvatars());
                info.addAllUpInfo(service.getYellowAvatars());
                info.addAllUpInfo(service.getPurpleWeapons());
                info.addAllUpInfo(service.getYellowWeapons());
                // StandardGacha_1001.prefab binds LightConePanel at slot 1 & slots 5-6 and Avatar panels at slots 2-4.
                info.addAllFeatured(service.getDefaultFeaturedIds());
            } else {
                // NoviceGacha_4001.prefab only binds 5-star standard avatars; never put light cones in up_info/featured.
                info.addAllUpInfo(service.getYellowAvatars());
                info.addAllUpInfo(service.getPurpleAvatars());
                info.addAllFeatured(service.getYellowAvatars());
            }
        } else {
            if (this.getRateUpItems4().length > 0) {
                info.addAllUpInfo(getRateUpItems4());
            }

            if (this.getRateUpItems5().length > 0) {
                info.addAllUpInfo(getRateUpItems5());
                info.addAllFeatured(getRateUpItems5());
            }
        }

        return info;
    }
}
