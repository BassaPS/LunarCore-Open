package emu.lunarcore.server.packet.send;

import java.util.ArrayList;
import java.util.concurrent.ThreadLocalRandom;

import emu.lunarcore.LunarCore;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeGacha4752;
import emu.lunarcore.server.packet.NativeGachaCatalog4752;

public class PacketGetGachaInfoScRsp extends BasePacket {

    public PacketGetGachaInfoScRsp(GameSession session) {
        super(CmdId.GetGachaInfoScRsp);

        var data = session.getServer().getGachaService().toProto(session.getPlayer());
        // Native clients echo this value in DoGacha; it is unrelated to the server's draw/pity RNG.
        data.setGachaRandom(ThreadLocalRandom.current().nextInt(1000, 1999));
        this.setData(NativeGacha4752.encode(data, NativeGachaCatalog4752::isAvailable));

        var advertised = new ArrayList<Integer>();
        for (var banner : data.getGachaInfoList()) {
            if (NativeGachaCatalog4752.isAvailable(banner.getGachaId())) advertised.add(banner.getGachaId());
        }
        LunarCore.getLogger().info("Gacha info: configured={}, advertised={}, ids={}, random_present=true",
                data.getGachaInfoList().length(), advertised.size(), advertised);
    }
}
