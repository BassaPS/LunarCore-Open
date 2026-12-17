package emu.lunarcore.server.packet.recv.gridfight;
import emu.lunarcore.game.gridfight.GridFightOpcodes;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
/** Explicitly rejects an unported operation; never acknowledges an unapplied effect or reward. */
@Opcodes(GridFightOpcodes.GridFightUpdateEquipTrackPriorityCsReq)
public final class HandlerGridFightUpdateEquipTrackPriorityCsReq extends PacketHandler {
 @Override public void handle(GameSession session, byte[] data) throws Exception {
  session.getPlayer().getGridFightManager().handle(GridFightOpcodes.GridFightUpdateEquipTrackPriorityCsReq, data, session.getRequestPacketId());
 }
}
