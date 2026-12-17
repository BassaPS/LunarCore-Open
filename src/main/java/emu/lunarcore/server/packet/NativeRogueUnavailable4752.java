package emu.lunarcore.server.packet;

import emu.lunarcore.server.game.GameSession;

/** Reviewed, unavailable DU actions. Used only after the normal handler lookup misses. */
public final class NativeRogueUnavailable4752 {
    private NativeRogueUnavailable4752() { }

    record ClosedResponse(int command, byte[] data) { }

    static ClosedResponse response(int request) {
        // Native descriptor and semantic map: divergent-universe-20261125-v1/unavailable-opcodes.json.
        return switch (request) {
            case 6016 -> closed(6030, 11);
            case 6018 -> closed(6058, 6);
            case 6019 -> closed(6011, 8);
            case 6021 -> closed(6092, 15);
            case 6029 -> closed(6032, 9);
            case 6034 -> closed(6025, 7);
            case 6049 -> closed(6080, 3);
            case 6052 -> closed(6022, 1);
            case 6053 -> closed(6048, 3);
            case 6064 -> closed(6055, 3);
            case 6076 -> closed(6027, 14);
            case 6078 -> closed(6077, 1);
            case 6091 -> closed(6097, 6);
            case 6094 -> closed(6065, 2);
            case 6099 -> closed(6057, 11);
            default -> null;
        };
    }

    private static ClosedResponse closed(int command, int retcodeField) {
        return new ClosedResponse(command, new byte[] {(byte) (retcodeField << 3), 9});
    }

    public static boolean tryHandleMissing(GameSession session, int request) {
        if (session.getState() != SessionState.ACTIVE) return false;
        var response = response(request);
        if (response == null) return false;
        var packet = new BasePacket(response.command());
        packet.setData(response.data());
        session.send(packet);
        return true;
    }
}
