package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.player.lineup.PlayerLineup;
import emu.lunarcore.proto.SyncLineupNotifyOuterClass.SyncLineupNotify;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;

public class PacketSyncLineupNotify extends BasePacket {
    public static final int REASON_NONE = 0;
    public static final int REASON_MP_ADD = 1;
    public static final int REASON_MP_ADD_PROP_HIT = 2;
    public static final int REASON_HP_ADD = 3;
    public static final int REASON_HP_ADD_PROP_HIT = 4;

    public PacketSyncLineupNotify(PlayerLineup lineup) {
        this(lineup, REASON_NONE);
    }

    public PacketSyncLineupNotify(PlayerLineup lineup, int... reasons) {
        super(CmdId.SyncLineupNotify);

        var data = SyncLineupNotify.newInstance()
                .setLineup(lineup.toProto());
        if (reasons != null) {
            for (int r : reasons) {
                var reasonEnum = emu.lunarcore.proto.SyncLineupReasonOuterClass.SyncLineupReason.forNumber(r);
                if (r > 0 && reasonEnum != null) data.addReasonList(reasonEnum);
            }
        }

        this.setData(data);
    }
}
