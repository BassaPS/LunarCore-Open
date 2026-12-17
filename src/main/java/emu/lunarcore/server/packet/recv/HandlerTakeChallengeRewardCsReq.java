package emu.lunarcore.server.packet.recv;

import java.util.List;

import emu.lunarcore.proto.TakenChallengeRewardInfoOuterClass.TakenChallengeRewardInfo;
import emu.lunarcore.server.game.GameSession;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.Opcodes;
import emu.lunarcore.server.packet.PacketHandler;
import emu.lunarcore.server.packet.send.PacketTakeChallengeRewardScRsp;
import emu.lunarcore.server.packet.NativeChallenge4752;

@Opcodes(CmdId.TakeChallengeRewardCsReq)
public class HandlerTakeChallengeRewardCsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] data) throws Exception {
        int groupId = NativeChallenge4752.parseGroup(data, false);

        synchronized (session.getPlayer()) {
            List<TakenChallengeRewardInfo> rewardInfos = session.getPlayer().getChallengeManager().takeRewards(groupId);
            try {
                var tierceReward = rewardInfos == null ? null
                        : emu.lunarcore.game.challenge.tierce.ChallengeTierceRewards.take(session.getPlayer(), groupId);
                session.send(new PacketTakeChallengeRewardScRsp(groupId, rewardInfos, tierceReward));
            } catch (RuntimeException failure) {
                emu.lunarcore.LunarCore.getLogger().warn("Tierce reward claim incomplete uid={} group={}: {}",
                        session.getPlayer().getUid(), groupId, failure.getClass().getSimpleName());
                session.send(new PacketTakeChallengeRewardScRsp(groupId, null));
            }
        }
    }

}
