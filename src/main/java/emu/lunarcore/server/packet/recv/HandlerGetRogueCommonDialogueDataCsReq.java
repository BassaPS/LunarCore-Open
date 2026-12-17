package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(CmdId.GetRogueCommonDialogueDataCsReq)
public class HandlerGetRogueCommonDialogueDataCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {

        var packet=new emu.lunarcore.server.packet.BasePacket(CmdId.GetRogueCommonDialogueDataScRsp);
        packet.setData(emu.lunarcore.game.rogue.RogueDialogueService.query(session.getPlayer()));
        session.send(packet);
    }

}
