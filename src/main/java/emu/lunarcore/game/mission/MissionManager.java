package emu.lunarcore.game.mission;

import java.util.*;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.MainMissionExcel;
import emu.lunarcore.data.excel.RewardExcel;
import emu.lunarcore.data.resource.ExcelMap;
import emu.lunarcore.data.resource.GameResource;
import emu.lunarcore.data.resource.ResourceType;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.player.BasePlayerManager;
import emu.lunarcore.game.player.Player;

/** Manages story missions and storylines with strict duplicate-reward prevention and legacy DB preservation. */
public final class MissionManager extends BasePlayerManager {
    private static final ExcelMap<StoryLineEntry> storyLineEntryMap = new ExcelMap<>();

    @ResourceType(name = {"StoryLine.json"}, gameDataClass = MissionManager.class)
    public static final class StoryLineEntry extends GameResource {
        public int StoryLineID;
        public int InitEntranceID;
        public int InitGroupID;
        public int InitAnchorID;
        @Override public int getId() { return StoryLineID; }
    }

    private final MissionProgress progress;

    public MissionManager(Player player, MissionProgress progress) {
        super(player);
        this.progress = progress;
        this.progress.normalize();
    }

    public MissionProgress getProgress() {
        return progress;
    }

    public boolean isEnabled() {
        return progress.missionEnabled;
    }

    public synchronized void setEnabled(boolean enabled) {
        if (progress.missionEnabled != enabled) {
            progress.missionEnabled = enabled;
            getPlayer().save();
        }
    }

    public synchronized boolean acceptMainMission(int mainMissionId) {
        if (mainMissionId <= 0) return false;
        MainMissionExcel excel = GameData.getMainMissionExcelMap().get(mainMissionId);
        if (excel == null) return false;
        if (progress.finishedMainMissionIds.contains(mainMissionId)) {
            return true; // Idempotent for already-finished missions.
        }
        boolean changed = false;
        if (!progress.missionEnabled) {
            progress.missionEnabled = true;
            changed = true;
        }
        if (progress.acceptedMainMissionIds.add(mainMissionId)) {
            changed = true;
        }
        if (progress.trackMissionId == 0) {
            progress.trackMissionId = mainMissionId;
            changed = true;
        }
        if (changed) {
            getPlayer().save();
        }
        return true;
    }

    public synchronized List<GameItem> finishMainMission(int mainMissionId) {
        if (mainMissionId <= 0) return List.of();
        MainMissionExcel excel = GameData.getMainMissionExcelMap().get(mainMissionId);
        if (excel == null) return List.of();
        boolean changed = false;
        if (progress.acceptedMainMissionIds.remove(mainMissionId)) changed = true;
        if (progress.finishedMainMissionIds.add(mainMissionId)) changed = true;

        List<GameItem> granted = List.of();
        if (excel.getRewardID() > 0 && progress.claimedMainMissionRewardIds.add(mainMissionId)) {
            RewardExcel reward = GameData.getRewardExcelMap().get(excel.getRewardID());
            if (reward != null && reward.getRewards() != null) {
                granted = getPlayer().getInventory().addItems(reward.getRewards(), true);
            }
            changed = true;
        }

        int next = excel.getNextTrackMainMission();
        if (next > 0 && GameData.getMainMissionExcelMap().containsKey(next)
                && !progress.finishedMainMissionIds.contains(next)) {
            if (progress.acceptedMainMissionIds.add(next)) changed = true;
            progress.trackMissionId = next;
            changed = true;
        } else if (progress.trackMissionId == mainMissionId) {
            progress.trackMissionId = progress.acceptedMainMissionIds.stream().findFirst().orElse(0);
            changed = true;
        }

        if (changed) {
            getPlayer().save();
        }
        return granted;
    }

    public synchronized boolean finishTalkSubMission(int subMissionId) {
        if (subMissionId <= 0) return false;
        boolean changed = false;
        if (progress.finishedSubMissionIds.add(subMissionId)) {
            changed = true;
        }
        if (!Integer.valueOf(1).equals(progress.subMissionProgress.get(subMissionId))) {
            progress.subMissionProgress.put(subMissionId, 1);
            changed = true;
        }
        // If a matching main mission exists by standard HSR prefix (subMissionId / 100), record progress.
        int inferredMain = subMissionId / 100;
        if (progress.missionEnabled && GameData.getMainMissionExcelMap().containsKey(inferredMain)
                && !progress.acceptedMainMissionIds.contains(inferredMain)
                && !progress.finishedMainMissionIds.contains(inferredMain)) {
            progress.acceptedMainMissionIds.add(inferredMain);
            changed = true;
        }
        if (changed) {
            getPlayer().save();
        }
        return true;
    }

    public synchronized boolean setTrackMission(int mainMissionId) {
        if (mainMissionId != 0 && !GameData.getMainMissionExcelMap().containsKey(mainMissionId)) {
            return false;
        }
        progress.trackMissionId = mainMissionId;
        getPlayer().save();
        return true;
    }

    public synchronized List<Integer> getUnfinishedStoryLineIds() {
        List<Integer> list = new ArrayList<>();
        if (progress.missionEnabled) {
            for (StoryLineEntry entry : storyLineEntryMap.values()) {
                if (!progress.finishedStoryLineIds.contains(entry.StoryLineID)) {
                    list.add(entry.StoryLineID);
                }
            }
            Collections.sort(list);
        }
        return list;
    }

    public static int storyLineCount() {
        return storyLineEntryMap.size();
    }
}
