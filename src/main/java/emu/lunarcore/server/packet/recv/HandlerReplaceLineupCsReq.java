package emu.lunarcore.server.packet.recv;

import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;
import java.util.HashSet;

import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.NativeLineup4752;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;

@Opcodes(CmdId.ReplaceLineupCsReq)
public class HandlerReplaceLineupCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        var req = NativeLineup4752.parseReplacement(data);
        var player = session.getPlayer();
        List<Integer> lineupList = new ArrayList<>(4);
        var usedSlots = new HashSet<Integer>();
        var usedAvatars = new HashSet<Integer>();
        boolean valid = !req.virtual() && req.leaderSlot() >= 0 && req.leaderSlot() < 4;
        int leader = 0;
        for (var slot : req.slots().stream().sorted(Comparator.comparingInt(NativeLineup4752.Slot::slot)).toList()) {
            if (slot.slot() < 0 || slot.slot() >= 4 || !usedSlots.add(slot.slot())) valid = false;
            if (slot.id() == 0) continue;
            var avatar = player.getAvatarById(slot.id());
            if (avatar == null || !usedAvatars.add(slot.id())
                    || (slot.assistUid() != 0 && slot.assistUid() != player.getUid())
                    || (slot.avatarType() != 0 && avatar != null && slot.avatarType() != avatar.getAvatarType().getNumber())) valid = false;
            if (slot.slot() == req.leaderSlot()) leader = lineupList.size();
            lineupList.add(slot.id());
        }
        boolean accepted = valid && player.getLineupManager().replaceLineup(req.index(), req.extraType(), lineupList, leader);
        var response = new BasePacket(CmdId.ReplaceLineupScRsp);
        response.setData(NativeLineup4752.result(3, accepted));
        session.send(response);
    }

}
