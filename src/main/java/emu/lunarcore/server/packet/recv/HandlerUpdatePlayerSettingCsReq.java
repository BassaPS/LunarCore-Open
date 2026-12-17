package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.NativeGameplay4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(NativeGameplay4752.CMD_UPDATE_PLAYER_SETTING_CS_REQ)
public class HandlerUpdatePlayerSettingCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeGameplay4752.parseUpdatePlayerSettingCsReq(data);
        var player = session.getPlayer();
        var prog = player.getPriorityAManager().getProgress();
        prog.normalize();

        // OINGMPMHDKF boolean flags matching OHKDPNBGPOA public display settings:
        //   2 = IFLMBNBPOKO (DisplayOnlineStatus), 8 = KKCJBGCFIDE (DisplayDiary),
        //  10 = ILGFEJBOCMC (DisplayCollection),  12 = BJODAFKFOEM (IsDisplayHeadFrame),
        //  13 = OJHJIOLBLJB (DisplayRecord)
        var bools = req.boolFields();
        if (bools.containsKey(2)) prog.setDisplayOnlineStatus(bools.get(2));
        if (bools.containsKey(8)) prog.setDisplayDiary(bools.get(8));
        if (bools.containsKey(10)) prog.setDisplayCollection(bools.get(10));
        if (bools.containsKey(12)) prog.setDisplayHeadFrame(bools.get(12));
        if (bools.containsKey(13)) prog.setDisplayRecord(bools.get(13));
        player.save();

        var rsp = new BasePacket(NativeGameplay4752.CMD_UPDATE_PLAYER_SETTING_SC_RSP);
        rsp.setData(NativeGameplay4752.encodeUpdatePlayerSettingScRsp(0, req.rawSettingBytes()));
        session.send(rsp);
    }
}
