package emu.lunarcore.server.packet;

import emu.lunarcore.data.excel.GachaBasicInfoExcel;
import emu.lunarcore.data.resource.ExcelMap;

/** Native resource availability only; never rewrites configured banners or pity. */
public final class NativeGachaCatalog4752 {
    // Field name is the ResourceLoader convention for the independent registry.
    private static final ExcelMap<GachaBasicInfoExcel> gachaBasicInfoExcelMap = new ExcelMap<>();

    private NativeGachaCatalog4752() {
    }

    public static boolean isAvailable(int id) {
        if (gachaBasicInfoExcelMap.size() == 0) {
            throw new IllegalStateException("Native GachaBasicInfo.json was not loaded; cannot advertise banners");
        }
        return gachaBasicInfoExcelMap.containsKey(id) && GachaAssetAvailability4752.isAvailable(id);
    }
}
