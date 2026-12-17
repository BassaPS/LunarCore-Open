package emu.lunarcore.data.excel;

import emu.lunarcore.data.resource.GameResource;
import emu.lunarcore.data.resource.ResourceType;
import emu.lunarcore.server.packet.NativeGachaCatalog4752;

/** Banner identifiers that the configured client's own UI can render. */
@ResourceType(name = {"GachaBasicInfo.json"}, gameDataClass = NativeGachaCatalog4752.class)
public final class GachaBasicInfoExcel extends GameResource {
    private int GachaID;

    @Override
    public int getId() {
        return GachaID;
    }
}
