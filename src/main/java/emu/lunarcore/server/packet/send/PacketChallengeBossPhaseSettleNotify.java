package emu.lunarcore.server.packet.send;

import emu.lunarcore.game.challenge.ChallengeInstance;
import emu.lunarcore.proto.BattleTargetListOuterClass.BattleTargetList;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeChallenge4752;

public final class PacketChallengeBossPhaseSettleNotify extends BasePacket {
    public PacketChallengeBossPhaseSettleNotify(ChallengeInstance instance, BattleTargetList targets) {
        super(CmdId.ChallengeBossPhaseSettleNotify);
        setData(NativeChallenge4752.bossPhaseSettlement(instance, targets));
    }
}
