package emu.lunarcore.game.rogue;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.ThreadLocalRandom;
import com.google.gson.JsonParser;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.rogue4752.RogueProtocol4752.*;

/** Pinned reference economics, isolated from ordinary-world item drops. */
public final class RogueBattleRewards {
    private RogueBattleRewards() {}
    private static final class Policy {
        static final int[] RANGE = load();
        private static int[] load() {
            try (var stream = RogueBattleRewards.class.getResourceAsStream("/rogue4752/m7h-battle-fragments-v1.json")) {
                if (stream == null) throw new IllegalStateException("Missing Classic battle fragment policy");
                var row = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                int min = row.get("minPerEncounter").getAsInt(), max = row.get("maxPerEncounter").getAsInt();
                if (!"m7h_445ac346_classic_battle_fragments_v1".equals(row.get("policyId").getAsString()) || min <= 0 || max < min || max == Integer.MAX_VALUE || row.get("excludeRoomType").getAsInt() != 7)
                    throw new IllegalArgumentException("Invalid Classic battle fragment policy");
                return new int[] {min, max};
            } catch (java.io.IOException failure) { throw new IllegalStateException(failure); }
        }
    }
    static int fragments(int encounters) {
        if (encounters <= 0) return 0;
        return Math.multiplyExact(ThreadLocalRandom.current().nextInt(Policy.RANGE[0], Policy.RANGE[1] + 1), encounters);
    }
    static void publish(Player player, RogueProgress.Run run, int gain) {
        var result = SyncRogueCommonActionResultScNotify.newInstance().setDLOJFEEHLIJ(101).setDisplayTypeValue(1);
        result.addCLGGKLNPLCK(MAOKMPOELCO.newInstance().setSourceValue(0).setQueuePosition(run.actionSeq)
            .setDetail(PKHKEEKIODC.newInstance().setDDCLCNPONOH(NPCIGEBNOFG.newInstance().setNum(gain).setDisplayType(1))));
        player.sendPacket(NativeRogue4752.packet(5698, result));
        player.sendPacket(NativeRogue4752.packet(1828, SyncRogueVirtualItemInfoScNotify.newInstance().setNIKDPODBIEF(NativeRogue4752.virtualItems(player.getRogueProgress()))));
    }
}
