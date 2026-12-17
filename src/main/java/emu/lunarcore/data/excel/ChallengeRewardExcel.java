package emu.lunarcore.data.excel;

import java.util.ArrayList;

import emu.lunarcore.data.GameDepot;
import emu.lunarcore.data.resource.GameResource;
import emu.lunarcore.data.resource.ResourceType;
import emu.lunarcore.data.resource.ResourceType.LoadPriority;
import lombok.Getter;

@Getter
@ResourceType(name = {"ChallengeMazeRewardLine.json", "ChallengeStoryRewardLine.json", "ChallengeBossRewardLine.json"}, loadPriority = LoadPriority.LOW)
public class ChallengeRewardExcel extends GameResource {
    private int GroupID;
    private int StarCount;
    private int RewardID;

    @Override
    public int getId() {
        return (GroupID << 16) + StarCount;
    }

    @Override
    public void onLoad() {
        if (StarCount < 0 || StarCount >= Long.SIZE) {
            throw new IllegalStateException("Challenge reward threshold cannot fit uint64 mask: " + StarCount);
        }
        var rewardLine = GameDepot.getChallengeRewardLines().computeIfAbsent(GroupID, x -> new ArrayList<>());
        for (var previous : rewardLine) {
            if (previous.getStarCount() != StarCount) continue;
            if (previous.getRewardID() != RewardID) {
                throw new IllegalStateException("Conflicting challenge reward definition group=" + GroupID + " stars=" + StarCount);
            }
            return;
        }
        rewardLine.add(this);
    }
}
