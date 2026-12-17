package emu.lunarcore.server.packet.recv;

import java.util.ArrayList;
import java.util.List;

import emu.lunarcore.data.GameData;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.NativeGameplay4752;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.send.PacketGetAvatarDataScRsp;

@Opcodes(NativeGameplay4752.CMD_SET_PLAYER_OUTFIT_CS_REQ)
public class HandlerSetPlayerOutfitCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var reqIds = NativeGameplay4752.parseSetPlayerOutfitCsReq(data);
        var player = session.getPlayer();
        var prog = player.getPriorityAManager().getProgress();
        prog.normalize();

        List<Integer> cleaned = new ArrayList<>();
        for (int outfitId : reqIds) {
            if (outfitId <= 0) continue;
            var excel = GameData.getPlayerOutfitBaseExcelMap().get(outfitId);
            if (excel != null && !cleaned.contains(outfitId)) {
                cleaned.add(outfitId);
            }
        }
        prog.setEquippedPlayerOutfits(cleaned);
        player.save();

        var rsp = new BasePacket(NativeGameplay4752.CMD_SET_PLAYER_OUTFIT_SC_RSP);
        rsp.setData(NativeGameplay4752.encodeSetPlayerOutfitScRsp(0));
        session.send(rsp);
        session.send(new PacketGetAvatarDataScRsp(player));
    }
}
