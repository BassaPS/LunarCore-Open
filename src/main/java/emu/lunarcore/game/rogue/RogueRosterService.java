package emu.lunarcore.game.rogue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.player.lineup.PlayerLineup;
import emu.lunarcore.game.scene.entity.EntityProp;
import emu.lunarcore.proto.ExtraLineupTypeOuterClass.ExtraLineupType;
import emu.lunarcore.server.packet.send.PacketSyncLineupNotify;

/** Classic downloaded bench and active party share the single durable run checkpoint. */
public final class RogueRosterService {
    private RogueRosterService() {}
    private static RogueProgress.Run context(Player player) {
        var instance = player.getInstance(RogueInstance.class); var scene = player.getScene();
        if (instance == null || scene == null || player.isInBattle() || !instance.owns(scene.getPlaneId(), scene.getFloorId())) return null;
        var run = instance.getRun(); return run.active && run.status == 1 && !run.pending() ? run : null;
    }
    public static byte[] download(Player player, NativeRogueDownload4752.Request request) { synchronized (player) {
        var run = context(player); var ids = request.owned();
        if (run == null || ids.isEmpty() || ids.size() > 4 || !request.trial().isEmpty() || new HashSet<>(ids).size() != ids.size()
                || ids.stream().anyMatch(id -> id <= 0 || player.getAvatarById(id) == null)) return NativeRogueDownload4752.response(1, List.of());
        var entity = player.getScene().getEntityById(request.propEntityId());
        if (!(entity instanceof EntityProp prop) || prop.getPropId() != 1001 || prop.getScene() != player.getScene()) return NativeRogueDownload4752.response(1, List.of());
        var room = run.currentRoom(); var data = RogueGameData.room(room.roomId);
        if (data == null || prop.getGroupId() != data.GroupID && !data.GroupWithContent.containsKey(prop.getGroupId())) return NativeRogueDownload4752.response(1, List.of());
        var previous = run.downloadedAvatarIds; var previousActors = run.actors;
        var downloaded = new ArrayList<>(run.downloaded()); var actors = new ArrayList<>(run.actors);
        for (int id : ids) if (!downloaded.contains(id)) {
            downloaded.add(id); var avatar = player.getAvatarById(id); var actor = new RogueProgress.Actor();
            actor.id = id; actor.hp = avatar.getMaxHp(); actor.sp = avatar.getMaxSp() / 2; actors.add(actor);
        }
        if (downloaded.size() != run.downloaded().size()) {
            try { run.downloadedAvatarIds = downloaded; run.actors = actors; player.save(); }
            catch (RuntimeException failure) { run.downloadedAvatarIds = previous; run.actors = previousActors; throw failure; }
        }
        // Native response appends downloaded IDs; it never silently appends a fifth active party slot.
        return NativeRogueDownload4752.response(0, ids);
    }}
    /** Called before PlayerLineup.replace, whose independent save would otherwise bypass the run checkpoint. */
    public static boolean replace(Player player, List<Integer> ids, int leader) { synchronized (player) {
        var run = context(player);
        if (run == null || !player.getRogueManager().validRoster(ids) || !run.downloaded().containsAll(ids)) return false;
        var lineup = player.getLineupManager().getExtraLineupByType(ExtraLineupType.LINEUP_ROGUE_VALUE);
        if (lineup != player.getCurrentLineup()) return false;
        var oldRoster = run.roster; var oldActors = run.actors; var oldSlots = new ArrayList<>(lineup.getAvatars());
        int oldLeader = lineup.getLeader(), oldSavedLeader = run.savedLeader, oldMp = run.savedMp;
        var beforeActors = new ArrayList<RogueProgress.Actor>();
        for (int id : run.downloaded()) { var avatar = player.getAvatarById(id); if (avatar == null) continue;
            var actor = new RogueProgress.Actor(); actor.id = id; actor.hp = avatar.getCurrentHp(lineup); actor.sp = avatar.getCurrentSp(lineup); beforeActors.add(actor); }
        try {
            var actors = new ArrayList<>(run.actors);
            for (var actor : beforeActors) if (oldRoster.contains(actor.id)) { actors.removeIf(a -> a.id == actor.id); actors.add(actor); }
            run.actors = actors; run.roster = new ArrayList<>(ids);
            lineup.getAvatars().clear(); lineup.getAvatars().addAll(ids);
            lineup.setLeader(leader >= 0 && leader < ids.size() ? leader : Math.min(oldLeader, ids.size() - 1));
            for (var actor : actors) if (ids.contains(actor.id)) { var avatar = player.getAvatarById(actor.id); avatar.setCurrentHp(lineup, actor.hp); avatar.setCurrentSp(lineup, actor.sp); }
            player.getRogueManager().saveRun();
        } catch (RuntimeException failure) {
            run.roster = oldRoster; run.actors = oldActors; run.savedLeader = oldSavedLeader; run.savedMp = oldMp;
            lineup.getAvatars().clear(); lineup.getAvatars().addAll(oldSlots); lineup.setLeader(oldLeader);
            for (var actor : beforeActors) { var avatar = player.getAvatarById(actor.id); avatar.setCurrentHp(lineup, actor.hp); avatar.setCurrentSp(lineup, actor.sp); }
            throw failure;
        }
        player.getScene().syncLineup(); player.sendPacket(new PacketSyncLineupNotify(lineup)); return true;
    }}
}
