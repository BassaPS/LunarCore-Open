package emu.lunarcore.data.excel;

import emu.lunarcore.data.resource.MultiKeyGameResource;
import emu.lunarcore.data.resource.ResourceType;
import lombok.Getter;

@Getter
@ResourceType(name = {"SpecialAvatar.json"})
public class SpecialAvatarExcel extends MultiKeyGameResource {
    private int SpecialAvatarID;
    private int WorldLevel;
    private int PlayerID;
    private int AvatarID;
    private int Level;
    private int Promotion;
    private int Rank;

    private int EquipmentID;
    private int EquipmentLevel;
    private int EquipmentPromotion;
    private int EquipmentRank;

    // Trial actor, lineup and temporary-storage IDs remain the native raw ID.
    public int getId() {
        return SpecialAvatarID;
    }

    @Override
    public int getPrimaryKey() {
        return SpecialAvatarID;
    }

    @Override
    public int getSecondaryKey() {
        return WorldLevel;
    }
}
