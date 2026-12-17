package emu.lunarcore.game.rogue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import emu.lunarcore.GameConstants;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.player.PlayerGameInstance;
import emu.lunarcore.game.player.lineup.PlayerLineup;
import emu.lunarcore.util.Position;
import emu.lunarcore.game.enums.PropState;
import emu.lunarcore.game.scene.entity.EntityMonster;
import emu.lunarcore.game.scene.entity.EntityProp;
import emu.lunarcore.proto.ExtraLineupTypeOuterClass.ExtraLineupType;
import emu.lunarcore.proto.rogue4752.RogueProtocol4752.*;
import emu.lunarcore.server.packet.send.PacketSyncLineupNotify;

/** Classic Rogue lifecycle port. World, roster, battle and inventory remain owned by their existing services. */
public final class RogueManager {
    private final Player player;
    private final RogueProgress progress;
    private Object enhancementConnection;
    private RogueProgress.Run enhancementRun;
    private final java.util.LinkedHashMap<Integer, EnhancementReplay> enhancementReplies = new java.util.LinkedHashMap<>();
    private record EnhancementReplay(int buffId, byte[] response) {}
    private boolean leaving;
    // Player is the sole lifecycle lock; setInstance invokes onLeave while holding it.
    public RogueManager(Player player) {
        this.player = player; this.progress = player.getRogueProgress();
        synchronized (player) {
            if (emu.lunarcore.LunarCore.getConfig().getServerOptions().completeUniverseTutorials) {
                if (progress.userCompletedTutorialAreas == null) progress.userCompletedTutorialAreas = new ArrayList<>();
                boolean changed = false;
                // Reviewed guide rows from this client's RogueAreaConfig; user policy, not earned progress.
                for (int id : new int[] {100, 110, 10100, 10101, 10102, 10103, 10104})
                    if (RogueGameData.area(id) != null && !progress.userCompletedTutorialAreas.contains(id)) {
                        progress.userCompletedTutorialAreas.add(id); changed = true;
                    }
                if (changed) player.save();
            }
        }
    }
    public RogueProgress.Run run() { return progress.run != null && progress.run.active ? progress.run : null; }
    public AGEHGBKOBEF info() { synchronized (player) { return NativeRogue4752.info(progress); } }
    private boolean enhancementContext(RogueProgress.Run run) {
        var instance=player.getInstance(RogueInstance.class);var scene=player.getScene();
        return run!=null&&run.status==1&&instance!=null&&instance.getRun()==run&&scene!=null&&instance.owns(scene.getPlaneId(),scene.getFloorId())&&!player.isInBattle()&&!run.pending();
    }
    public byte[] enhancementInfo() { synchronized(player) {
        var run=run();if(!enhancementContext(run))return NativeRogueEnhance4752.query(emu.lunarcore.server.packet.Retcode.ROGUE_STATUS_NOT_MATCH.getVal(),List.of());
        var offers=run.blessings.stream().map(NativeRogueEnhance4752::offer).filter(java.util.Objects::nonNull).sorted(java.util.Comparator.comparingInt(NativeRogueEnhance4752.Offer::buffId)).toList();
        return NativeRogueEnhance4752.query(0,offers);
    }}
    /** Only the active Rogue wallet and one owned blessing change; the normal inventory/actors are untouched. */
    public byte[] enhanceBuff(int buffId,int packetId) { synchronized(player) {
        var run=run();
        if(enhancementConnection!=player.getSession()||enhancementRun!=run){enhancementConnection=player.getSession();enhancementRun=run;enhancementReplies.clear();}
        var replay=packetId==0?null:enhancementReplies.get(packetId);
        if(replay!=null)return replay.buffId()==buffId?replay.response().clone():NativeRogueEnhance4752.result(emu.lunarcore.server.packet.Retcode.REQ_PARA_INVALID.getVal(),0,0);
        int code=emu.lunarcore.server.packet.Retcode.ROGUE_STATUS_NOT_MATCH.getVal();NativeRogueEnhance4752.Offer offer=null;
        var owned=run==null?null:run.blessings.stream().filter(buff->buff.id==buffId).findFirst().orElse(null);
        if(enhancementContext(run)){
            offer=NativeRogueEnhance4752.offer(owned);
            if(offer==null)code=emu.lunarcore.server.packet.Retcode.ROGUE_SELECT_BUFF_NOT_EXIST.getVal();
            else if(run.coin<offer.cost())code=emu.lunarcore.server.packet.Retcode.ROGUE_COIN_NOT_ENOUGH.getVal();
            else{
                int previousCoin=run.coin,previousLevel=owned.level;
                try{run.coin-=offer.cost();owned.level=offer.nextLevel();player.save();}
                catch(RuntimeException error){run.coin=previousCoin;owned.level=previousLevel;throw error;}
                code=0;
                player.sendPacket(NativeRogue4752.packet(1828,SyncRogueVirtualItemInfoScNotify.newInstance().setNIKDPODBIEF(NativeRogue4752.virtualItems(player.getRogueProgress()))));
            }
        }
        var response=NativeRogueEnhance4752.result(code,buffId,code==0?offer.nextLevel():0);
        if(packetId!=0){enhancementReplies.put(packetId,new EnhancementReplay(buffId,response.clone()));while(enhancementReplies.size()>32)enhancementReplies.remove(enhancementReplies.keySet().iterator().next());}
        emu.lunarcore.LunarCore.getLogger().debug("Classic Rogue enhance uid={} buff={} cost={} retcode={}",player.getUid(),buffId,offer==null?0:offer.cost(),code);
        return response;
    }}
    public void restoreBeforeScene() {
        synchronized (player) {
            var run = run(); if (run == null) return;
            var room = run.currentRoom(); var row = room == null ? null : RogueGameData.room(room.roomId);
            if (progress.schemaVersion != 1 || !validRoster(run.roster) || !RogueGameData.usable(row) || row.MapEntrance != player.getEntryId()) {
                run.active = false; player.save(); return;
            }
            var lineup = player.getLineupManager().getExtraLineupByType(ExtraLineupType.LINEUP_ROGUE_VALUE);
            configureRoster(lineup, run.roster, run.savedLeader); lineup.setMp(Math.max(0, Math.min(run.savedMp, lineup.getMaxMp())));
            for (var actor : run.actors) {
                var avatar = player.getAvatarById(actor.id);
                if (avatar != null && run.roster.contains(actor.id)) { avatar.setCurrentHp(lineup, actor.hp); avatar.setCurrentSp(lineup, actor.sp); }
            }
            player.getLineupManager().setCurrentExtraLineup(ExtraLineupType.LINEUP_ROGUE_VALUE, false);
            player.setInstance(new RogueInstance(player, this, run));
        }
    }
    public boolean validRoster(List<Integer> ids) {
        return ids != null && !ids.isEmpty() && ids.size() <= 4 && new HashSet<>(ids).size() == ids.size()
                && ids.stream().allMatch(id -> id > 0 && player.getAvatarById(id) != null);
    }
    private static void configureRoster(emu.lunarcore.game.player.lineup.PlayerLineup lineup, List<Integer> roster, int leader) {
        // PlayerLineup.replace also sends a notify. Prepare the extra roster quietly
        // so login/start packets remain in the native scene/lineup initialization order.
        lineup.getAvatars().clear(); lineup.getAvatars().addAll(roster);
        lineup.setLeader(Math.max(0, Math.min(leader, roster.size() - 1))); lineup.save();
    }
    private record ActorSnapshot(int id, int hp, int sp, int entityId) {}
    private final class LineupSnapshot {
        final PlayerLineup lineup;
        final List<Integer> roster;
        final List<ActorSnapshot> actors = new ArrayList<>();
        final int leader, mp, currentExtra;
        final Position pos = player.getPos().clone(), rot = player.getRot().clone();
        LineupSnapshot(PlayerLineup lineup, List<Integer> additional) {
            this.lineup = lineup; roster = new ArrayList<>(lineup.getAvatars()); leader = lineup.getLeader(); mp = lineup.getMp();
            currentExtra = player.getLineupManager().getCurrentExtraIndex();
            var ids = new HashSet<>(roster); ids.addAll(additional); ids.addAll(player.getCurrentLineup().getAvatars());
            for (int id : ids) { var avatar = player.getAvatarById(id); if (avatar != null)
                actors.add(new ActorSnapshot(id, avatar.getCurrentHp(lineup), avatar.getCurrentSp(lineup), avatar.getEntityId())); }
        }
        void restore() {
            lineup.getAvatars().clear(); lineup.getAvatars().addAll(roster); lineup.setLeader(leader); lineup.setMp(mp); lineup.save();
            for (var state : actors) { var avatar = player.getAvatarById(state.id); if (avatar != null) {
                avatar.setCurrentHp(lineup, state.hp); avatar.setCurrentSp(lineup, state.sp); avatar.setEntityId(state.entityId); } }
            player.getPos().set(pos); player.getRot().set(rot);
            player.getLineupManager().setCurrentExtraLineup(currentExtra, false);
        }
    }
    private void setInstanceQuietly(PlayerGameInstance instance) {
        boolean previous = leaving; leaving = true;
        try { player.setInstance(instance); } finally { leaving = previous; }
    }
    public int start(StartRogueCsReq request) {
        synchronized (player) {
            if (player.isInBattle() || player.getInstance() != null || run() != null || request.getUnfinishedStoryLineIdList().length() != 0) return 1;
            List<Integer> roster = new ArrayList<>(); for (int id : request.getNOEPBNMJFGL()) roster.add(id);
            if (!validRoster(roster)) return 1;
            // Primary Lua/native StartRogueWithAeon passes banned Aeon IDs in field13.
            // This list is not a trial-avatar roster; the other native list remains unsupported.
            List<Integer> banned = new ArrayList<>();
            for (int id : request.getJKPIPNMGGOA()) {
                if (id <= 0 || RogueGameData.aeon(id) == null || id == request.getAFEMBLFCCCH() || banned.contains(id)) return 1;
                banned.add(id);
            }
            if (!banned.isEmpty() && (RogueGameData.maxBannedAeons() < 0 || banned.size() > RogueGameData.maxBannedAeons())) return 1;
            var next = RogueGameData.createRun(request.getAreaId(), request.getAFEMBLFCCCH(), roster);
            if (next == null || next.aeonId > 7) return 1;
            next.bannedAeonIds.addAll(banned);
            next.returnEntryId = player.getEntryId(); next.returnPos.set(player.getPos()); next.returnRot.set(player.getRot());
            // Existing LunarCore configured starting currency; this is a reference policy, not an official claim.
            next.coin = GameConstants.ROGUE_START_COIN_COUNT;
            var lineup = player.getLineupManager().getExtraLineupByType(ExtraLineupType.LINEUP_ROGUE_VALUE);
            var snapshot = new LineupSnapshot(lineup, roster); var previousRun = progress.run; var previousInstance = player.getInstance();
            boolean committed = false;
            try {
                configureRoster(lineup, roster, 0); lineup.setMp(Math.min(3, lineup.getMaxMp()));
                for (int id : roster) { var avatar = player.getAvatarById(id); avatar.setCurrentHp(lineup, avatar.getMaxHp()); avatar.setCurrentSp(lineup, avatar.getMaxSp() / 2); }
                progress.run = next;
                player.getLineupManager().setCurrentExtraLineup(ExtraLineupType.LINEUP_ROGUE_VALUE, false);
                player.setInstance(new RogueInstance(player, this, next));
                if (!loadRoom(next.startSiteId, false)) return 1;
                committed = true; saveRun(); return 0;
            } finally {
                if (!committed) { setInstanceQuietly(previousInstance); progress.run = previousRun; snapshot.restore(); player.save(); }
            }
        }
    }
    public int enter(int siteId, int roomId) {
        synchronized (player) {
            var run = run();
            if (run == null || run.status != 1 || player.isInBattle() || run.pending()) return 1;
            var current = run.currentRoom();
            if (current == null || !current.cleared && !current.skipped) return 1;
            if (siteId == 0) {
                List<Integer> matches = current.nextSites.stream().filter(id -> run.room(id) != null && run.room(id).roomId == roomId).toList();
                if (matches.size() != 1) return 1; siteId = matches.get(0);
            }
            var target = run.room(siteId);
            if (target == null || !current.nextSites.contains(siteId) || target.status == 4 || roomId != 0 && roomId != target.roomId) return 1;
            if (!RogueGameData.usable(RogueGameData.room(target.roomId))) return 1;
            saveRun(); return loadRoom(siteId, true) ? 0 : 1;
        }
    }
    private boolean loadRoom(int siteId, boolean notifyPrevious) {
        var run = run(); var target = run == null ? null : run.room(siteId);
        var row = target == null ? null : RogueGameData.room(target.roomId);
        if (!RogueGameData.usable(row)) return false;
        var entry = GameData.getMapEntranceExcelMap().get(row.MapEntrance);
        var anchor = GameData.getFloorInfo(entry.getPlaneID(), entry.getFloorID()).getAnchorInfo(row.GroupID, 1);
        var previous = run.currentRoom();
        int previousSite = run.currentSiteId, previousTargetStatus = target.status;
        var beforePos = player.getPos().clone(); var beforeRot = player.getRot().clone();
        run.currentSiteId = siteId; target.status = run.win && target.cleared ? 4 : 3;
        boolean loaded = false;
        try { loaded = player.loadScene(entry.getPlaneID(), entry.getFloorID(), entry.getId(), anchor.getPos(), anchor.getRot(), false); }
        finally { if (!loaded) { run.currentSiteId = previousSite; target.status = previousTargetStatus; player.getPos().set(beforePos); player.getRot().set(beforeRot); } }
        if (!loaded) {
            return false;
        }
        if (previous != null && previous != target) { previous.status = 4; if (notifyPrevious) notifyRoom(previous); }
        // Purchases in Transaction rooms and services in Respite rooms are optional. Leaving does not grant an outcome.
        if ((row.RogueRoomType == 8 || row.RogueRoomType == 5) && target.monsters.isEmpty()) target.cleared = true;
        refreshDoors(); return true;
    }
    public boolean resumeScene() {
        synchronized (player) {
            var run = run(); if (run == null || player.isInBattle()) return false;
            if (!validRoster(run.roster) || run.currentRoom() == null) return false;
            var previousInstance = player.getInstance();
            if (previousInstance != null && player.getInstance(RogueInstance.class) == null) return false;
            var lineup = player.getLineupManager().getExtraLineupByType(ExtraLineupType.LINEUP_ROGUE_VALUE);
            var snapshot = new LineupSnapshot(lineup, run.roster); boolean loaded = false;
            try {
                if (previousInstance == null) {
                    configureRoster(lineup, run.roster, run.savedLeader); lineup.setMp(Math.max(0, Math.min(run.savedMp, lineup.getMaxMp())));
                    for (var actor : run.actors) { var avatar = player.getAvatarById(actor.id);
                        if (avatar != null && run.roster.contains(actor.id)) { avatar.setCurrentHp(lineup, actor.hp); avatar.setCurrentSp(lineup, actor.sp); } }
                    player.setInstance(new RogueInstance(player, this, run));
                }
                player.getLineupManager().setCurrentExtraLineup(ExtraLineupType.LINEUP_ROGUE_VALUE, false);
                loaded = loadRoom(run.currentSiteId, false); if (loaded) saveRun(); return loaded;
            } finally { if (!loaded) { setInstanceQuietly(previousInstance); snapshot.restore(); } }
        }
    }
    public int quit() {
        synchronized (player) {
            var run = run(); if (run == null || player.isInBattle()) return 1;
            run.status = 4; saveRun(); return 0;
        }
    }
    public int leave() {
        synchronized (player) {
            var run = run(); if (run == null || player.isInBattle()) return 1;
            var destination = returnScene(run);
            if (destination == null) return 1;
            var snapshot = new LineupSnapshot(player.getLineupManager().getExtraLineupByType(ExtraLineupType.LINEUP_ROGUE_VALUE), run.roster);
            boolean loaded = false;
            try {
                // Keep this instance until the normal scene has actually loaded; its loader
                // override is scoped to the Rogue room, so it cannot hijack the return scene.
                player.getLineupManager().setCurrentExtraLineup(0, false);
                loaded = player.loadScene(destination.plane, destination.floor, destination.entry, destination.pos, destination.rot, false);
                if (!loaded) return 1;
                int clearedRooms = (int) run.rooms.stream().filter(rm -> rm.cleared).count();
                int earnedScore = Math.addExact(Math.addExact(clearedRooms * 400, run.blessings.size() * 100), run.win ? 2000 : 0);
                int earnedAbilityPts = Math.max(30, earnedScore / 10);
                progress.weeklyScore = Math.addExact(progress.weeklyScore, earnedScore);
                progress.abilityPoints = Math.addExact(progress.abilityPoints, earnedAbilityPts);
                if (run.aeonId > 0) {
                    if (progress.aeonExp == null) progress.aeonExp = new java.util.HashMap<>();
                    progress.aeonExp.merge(run.aeonId, run.win ? 300 : Math.max(50, clearedRooms * 40), Integer::sum);
                }
                if (progress.discoveredBuffs == null) progress.discoveredBuffs = new ArrayList<>();
                for (var b : run.blessings) if (!progress.discoveredBuffs.contains(b.id)) progress.discoveredBuffs.add(b.id);
                run.status = 4; saveRun(); setInstanceQuietly(null); run.active = false; player.save();
                player.sendPacket(NativeRogue4752.packet(1869, SyncRogueFinishScNotify.newInstance().setNLEOMLNOKCC(NativeRogue4752.finish(run))));
                return 0;
            } finally { if (!loaded) snapshot.restore(); }
        }
    }
    private record ReturnScene(int plane, int floor, int entry, Position pos, Position rot) {}
    private ReturnScene returnScene(RogueProgress.Run run) {
        var entry = GameData.getMapEntranceExcelMap().get(run.returnEntryId);
        var plane = entry == null ? null : GameData.getMazePlaneExcelMap().get(entry.getPlaneID());
        if (plane != null && plane.getPlaneType() != emu.lunarcore.game.enums.PlaneType.Rogue
                && GameData.getFloorInfo(entry.getPlaneID(), entry.getFloorID()) != null && run.returnPos != null && run.returnRot != null)
            return new ReturnScene(entry.getPlaneID(), entry.getFloorID(), entry.getId(), run.returnPos.clone(), run.returnRot.clone());
        entry = GameData.getMapEntranceExcelMap().get(GameConstants.ROGUE_ENTRANCE);
        plane = entry == null ? null : GameData.getMazePlaneExcelMap().get(entry.getPlaneID());
        var floor = entry == null ? null : GameData.getFloorInfo(entry.getPlaneID(), entry.getFloorID());
        var anchor = floor == null ? null : floor.getAnchorInfo(entry.getStartGroupID(), entry.getStartAnchorID());
        return plane == null || plane.getPlaneType() == emu.lunarcore.game.enums.PlaneType.Rogue || anchor == null ? null
                : new ReturnScene(entry.getPlaneID(), entry.getFloorID(), entry.getId(), anchor.getPos().clone(), anchor.getRot().clone());
    }
    public void onInstanceLeave(RogueProgress.Run run) {
        synchronized (player) {
            if (!leaving && progress.run == run && run.active) { saveRun(); run.active = false; run.status = 4; player.save(); }
        }
    }
    public void saveRun() {
        synchronized (player) {
            var run = run(); if (run == null) return;
            var lineup = player.getLineupManager().getExtraLineupByType(ExtraLineupType.LINEUP_ROGUE_VALUE);
            run.savedMp = lineup.getMp(); run.savedLeader = lineup.getLeader();
            var previousActors = new ArrayList<>(run.actors); run.actors = new ArrayList<>();
            for (var actor : previousActors) if (!run.roster.contains(actor.id) && run.downloaded().contains(actor.id)) run.actors.add(actor);
            for (int id : run.roster) { var avatar = player.getAvatarById(id); if (avatar == null) continue;
                var actor = new RogueProgress.Actor(); actor.id = id; actor.hp = avatar.getCurrentHp(lineup); actor.sp = avatar.getCurrentSp(lineup); run.actors.add(actor); }
            player.save();
        }
    }
    /** An explicit GM recovery path, not a completed occurrence or a free event reward. */
    public boolean skipUnsupportedEncounter() { synchronized (player) {
        var run = run(); var instance = player.getInstance(RogueInstance.class); var scene = player.getScene();
        if (run == null || run.status != 1 || run.pending() || player.isInBattle() || instance == null || scene == null
                || !instance.owns(scene.getPlaneId(), scene.getFloorId())) return false;
        var room = run.currentRoom(); var row = instance.roomData();
        if (row == null || row.RogueRoomType != 4 || room.cleared || !room.monsters.isEmpty() || room.dialogue != null) return false;
        var changed = new java.util.LinkedHashMap<RogueProgress.Room, Integer>();
        for (int site : room.nextSites) { var next = run.room(site); if (next != null && next.status < 2) changed.put(next, next.status); }
        if (!room.skipped || !changed.isEmpty()) {
            boolean oldSkipped = room.skipped; room.skipped = true;
            changed.keySet().forEach(next -> next.status = 2);
            try { player.save(); }
            catch (RuntimeException failure) { room.skipped = oldSkipped; changed.forEach((next, status) -> next.status = status); throw failure; }
        }
        for (var next : changed.keySet()) notifyRoom(next);
        refreshDoors(); return true;
    }}
    public void notifyRoom(RogueProgress.Room room) {
        var run = run(); if (run != null) player.sendPacket(NativeRogue4752.packet(1838, SyncRogueMapRoomScNotify.newInstance().setMapId(run.mapId).setHNEANMNJHDB(NativeRogue4752.room(room))));
    }
    public void notifyStatus() { var run = run(); if (run != null) player.sendPacket(NativeRogue4752.packet(1834, SyncRogueStatusScNotify.newInstance().setStatusValue(run.status))); }
    public void notifyPending() {
        var run = run(); if (run != null && run.pending()) {
            // The client routes this notification by mode, independently of the active scene/query.
            var packet = SyncRogueCommonPendingActionScNotify.newInstance().setDLOJFEEHLIJ(101).setAction(NativeRogue4752.pending(run));
            emu.lunarcore.LunarCore.getLogger().debug("Classic Rogue pending uid={} mode=101 queue={} remaining={} offers={}", player.getUid(), run.actionSeq, run.pendingDrafts, run.draft.size());
            player.sendPacket(NativeRogue4752.packet(5697, packet)); player.sendPacket(NativeRogue4752.packet(5697, packet));
        }
    }
    public void refreshDoors() {
        synchronized (player) {
            var run = run(); if (run == null || player.getScene() == null || run.currentRoom() == null) return;
            for (EntityProp prop : player.getScene().getEntities(EntityProp.class)) if (prop instanceof RogueEntityProp door && door.hasDestination())
                door.setState((run.currentRoom().cleared || run.currentRoom().skipped) && !run.pending() ? PropState.Open : PropState.Closed);
        }
    }
    public void createDraft(List<RogueGameData.Buff> pool, int count) {
        synchronized (player) {
            var run = run(); if (run == null || count <= 0) return;
            // Rapid technique hits may finish another encounter before the first choice is acknowledged.
            // Keep its offer and sequence stable instead of overwriting an in-flight selection.
            if (run.pending()) { run.pendingDrafts = Math.addExact(run.pendingDrafts, count); return; }
            run.draftPool = pool.stream().filter(row -> allowedBuff(run, row)).map(RogueGameData.Buff::getId).distinct().toList(); run.pendingDrafts = count; run.rerollLimit = 0;
            draw(run);
        }
    }
    private void draw(RogueProgress.Run run) {
        List<Integer> available = new ArrayList<>(run.draftPool.stream().filter(id -> { var row = RogueGameData.buffKey(id); return row != null && allowedBuff(run, row) && run.blessings.stream().noneMatch(buff -> buff.id == row.MazeBuffID && buff.level >= row.MazeBuffLevel); }).toList());
        Collections.shuffle(available);
        run.draft = new ArrayList<>(available.subList(0, Math.min(3, available.size()))); run.rerolls = 0;
        if (!run.draft.isEmpty()) run.actionSeq += 2;
        else run.pendingDrafts = 0;
    }
    static boolean allowedBuff(RogueProgress.Run run, RogueGameData.Buff row) {
        if (run.bannedAeonIds == null) return true; // Old checkpoints predate path exclusions.
        for (int id : run.bannedAeonIds) {
            var aeon = RogueGameData.aeon(id);
            if (aeon != null && aeon.RogueBuffType == row.RogueBuffType) return false;
        }
        return true;
    }
    public byte[] handlePending(byte[] bytes) throws IOException {
        synchronized (player) {
            var request = OFEDNNJIJFL.parseFrom(bytes); var run = run();
            var response = HandleRogueCommonPendingActionScRsp.newInstance().setRetcode(1);
            if(run!=null&&run.status==1&&!player.isInBattle()){
                var reforge=RogueBlessingReforge.handle(player,run,request);
                if(reforge!=null)return reforge;
            }
            if (run == null || run.status != 1 || !run.pending() || request.getMPLGEEGOAMC() != run.actionSeq || player.isInBattle()) return response.toByteArray();
            if (request.hasDLKIKBIDJDB()) {
                int id = request.getDLKIKBIDJDB().getBAOFIGFFMLN();
                var chosen = run.draft.stream().map(RogueGameData::buffKey).filter(row -> row != null && row.MazeBuffID == id).findFirst().orElse(null);
                if (chosen == null || !allowedBuff(run, chosen)) return response.toByteArray();
                var oldBlessings=new ArrayList<>(run.blessings);var oldDraft=new ArrayList<>(run.draft);var oldPool=new ArrayList<>(run.draftPool);var oldActors=new ArrayList<>(run.actors);
                int oldCount=run.pendingDrafts,oldQueue=run.actionSeq,oldRerolls=run.rerolls,oldLimit=run.rerollLimit,oldMp=run.savedMp,oldLeader=run.savedLeader;
                var rewardTicket=RogueDialogueBattle.rewardTicket(run);int oldRewardIndex=rewardTicket==null?0:rewardTicket.rewardIndex;
                try {
                    run.blessings.removeIf(buff -> buff.id == id); run.blessings.add(new RogueProgress.Blessing(id, chosen.MazeBuffLevel)); run.draft.clear(); run.pendingDrafts--;
                    if (progress.discoveredBuffs == null) progress.discoveredBuffs = new ArrayList<>();
                    if (!progress.discoveredBuffs.contains(id)) progress.discoveredBuffs.add(id);
                    if (run.pendingDrafts > 0) draw(run); else if(!RogueDialogueBattle.advanceReward(run,this))offerResonance(run);
                    saveRun();
                } catch(RuntimeException failure) {
                    if(rewardTicket!=null)rewardTicket.rewardIndex=oldRewardIndex;
                    run.blessings=oldBlessings;run.draft=oldDraft;run.draftPool=oldPool;run.actors=oldActors;run.pendingDrafts=oldCount;run.actionSeq=oldQueue;run.rerolls=oldRerolls;run.rerollLimit=oldLimit;run.savedMp=oldMp;run.savedLeader=oldLeader;throw failure;
                }
                response.setRetcode(0).setQueuePosition(request.getMPLGEEGOAMC()).setBFNEPPCNOOI(request.getMPLGEEGOAMC());
                refreshDoors();
                player.sendPacket(NativeRogue4752.packet(5698, NativeRogue4752.buffResult(chosen.MazeBuffID, chosen.MazeBuffLevel, request.getMPLGEEGOAMC())));
                return response.toByteArray();
            }
            // A reroll fee is not verified for this client. Do not silently turn an
            // unresolved cost into a free interaction, including old positive counters.
            return response.toByteArray();
        }
    }
    void offerResonance(RogueProgress.Run run) {
        var aeon = RogueGameData.aeon(run.aeonId); if (aeon == null || run.pending()) return;
        int path = 0, resonance = 0;
        for (var owned : run.blessings) { var row = RogueGameData.buff(owned.id, owned.level); if (row == null) continue;
            if (row.RogueBuffType == aeon.RogueBuffType && "Normal".equals(row.BattleEventBuffType)) path++;
            else if (row.AeonID == aeon.AeonID && !"Normal".equals(row.BattleEventBuffType)) resonance++;
        }
        int threshold = switch (resonance) { case 0 -> 3; case 1 -> 6; case 2 -> 10; case 3 -> 14; default -> Integer.MAX_VALUE; };
        if (path < threshold) return;
        var pool = RogueGameData.pool(resonance == 0 ? aeon.BattleEventBuffGroup : aeon.BattleEventEnhanceBuffGroup);
        if (pool.isEmpty()) return;
        createDraft(pool, 1); run.rerollLimit = 0;
    }
}
