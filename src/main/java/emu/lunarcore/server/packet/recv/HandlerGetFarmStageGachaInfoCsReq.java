package emu.lunarcore.server.packet.recv;

import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.NativeCocoon4752;
import emu.lunarcore.server.packet.send.PacketGetFarmStageGachaInfoScRsp;

@Opcodes(CmdId.GetFarmStageGachaInfoCsReq)
public class HandlerGetFarmStageGachaInfoCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        session.send(new PacketGetFarmStageGachaInfoScRsp(NativeCocoon4752.parseFarmIds(data)));
    }

}
