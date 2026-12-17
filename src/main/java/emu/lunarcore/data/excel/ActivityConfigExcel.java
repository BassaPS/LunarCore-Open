package emu.lunarcore.data.excel;

import emu.lunarcore.data.resource.GameResource;
import emu.lunarcore.data.resource.ResourceType;
import emu.lunarcore.server.packet.NativeActivitySchedule4752;
import lombok.Getter;

/** Native activity module-to-panel links, separate from player activity progress. */
@Getter
@ResourceType(name = {"ActivityConfig.json"}, gameDataClass = NativeActivitySchedule4752.class)
public final class ActivityConfigExcel extends GameResource {
    private int ActivityID;
    private int ActivityPanelID;
    private int[] ActivityModuleIDList;

    @Override
    public int getId() {
        return ActivityID;
    }
}
