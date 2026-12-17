package emu.lunarcore.server.packet.recv;

import emu.lunarcore.proto.SelectPhoneThemeCsReqOuterClass.SelectPhoneThemeCsReq;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.send.PacketSelectPhoneThemeScRsp;

@Opcodes(CmdId.SelectPhoneThemeCsReq)
public class HandlerSelectPhoneThemeCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = SelectPhoneThemeCsReq.parseFrom(data);
        var player = session.getPlayer();
        int prev = player.getPhoneTheme();

        if (player.setPhoneTheme(req.getThemeId())) {
            // Success
            session.send(new PacketSelectPhoneThemeScRsp(prev, req.getThemeId()));
        } else {
            // Failure (player didnt have the phone theme)
            session.send(new PacketSelectPhoneThemeScRsp());
        }
    }

}
