package emu.lunarcore.server.packet.send;

import java.util.Collection;

import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeGameplay4752;

public class PacketComposeSelectedRelicScRsp extends BasePacket {

    public PacketComposeSelectedRelicScRsp(int composeId, Collection<GameItem> returnList) {
        this(returnList != null && !returnList.isEmpty() ? 0 : 1, composeId, returnList);
    }

    public PacketComposeSelectedRelicScRsp(int retcode, int composeId, Collection<GameItem> returnList) {
        super(CmdId.ComposeSelectedRelicScRsp);
        this.setData(NativeGameplay4752.encodeComposeSelectedRelicScRsp(retcode, composeId, returnList));
    }
}
