package emu.lunarcore.server.packet.send;

import emu.lunarcore.proto.SceneInfoOuterClass.SceneInfo;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeChallenge4752;

public final class PacketEnterChallengeNextPhaseScRsp extends BasePacket {
    public PacketEnterChallengeNextPhaseScRsp(SceneInfo scene, int retcode) {
        super(CmdId.EnterChallengeNextPhaseScRsp);
        setData(NativeChallenge4752.phaseResponse(scene, retcode, false));
    }
}
