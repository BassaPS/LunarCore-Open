package emu.lunarcore.game.rogue.tourn;

import java.io.IOException;
import java.util.*;
import emu.lunarcore.LunarCore;
import emu.lunarcore.data.GameData;
import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.battle.MazeBuff;
import emu.lunarcore.game.inventory.ItemParamMap;
import emu.lunarcore.game.enums.ItemMainType;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.player.PlayerGameInstance;
import emu.lunarcore.game.scene.entity.EntityMonster;
import emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus;
import emu.lunarcore.proto.ItemListOuterClass.ItemList;
import emu.lunarcore.server.packet.*;
import emu.lunarcore.server.packet.send.PacketEnterSceneByServerScNotify;

/** DU owns its saved run, virtual currency and completion. Real inventory is touched only by explicit claims. */
public final class RogueTournManager {
    private static final int LINEUP=14, FAIL=1, CLOSED=9;
    private final Player player;
    private final RogueTournProgress progress;
    private final RogueTournGameData data;
    private static final com.google.gson.Gson SNAPSHOTS = new com.google.gson.Gson();
    private boolean committingExit;
    private String previewedRun = "";
    public RogueTournManager(Player player){this.player=player;this.progress=player.getRogueTournProgress();this.data=RogueTournGameData.configured();normalize();}
    /** Dependency injection for detached real-service tests; never opens a database. */
    public RogueTournManager(Player player,RogueTournProgress progress,RogueTournGameData data){this.player=player;this.progress=progress;this.data=data;normalize();}
    private void normalize(){if(progress.archives==null)progress.archives=new ArrayList<>();if(progress.claimedExpRewards==null)progress.claimedExpRewards=new ArrayList<>();if(progress.completedAreas==null)progress.completedAreas=new ArrayList<>();if(progress.policyCompletedGuides==null)progress.policyCompletedGuides=new ArrayList<>();if(progress.discoveredBuffs==null)progress.discoveredBuffs=new ArrayList<>();if(progress.discoveredFormulas==null)progress.discoveredFormulas=new ArrayList<>();if(progress.discoveredMiracles==null)progress.discoveredMiracles=new ArrayList<>();if(progress.permanentTalents==null)progress.permanentTalents=new ArrayList<>();if(progress.seasonTalents==null)progress.seasonTalents=new ArrayList<>();if(progress.buildRefs==null)progress.buildRefs=new ArrayList<>();if(data!=null&&LunarCore.getConfig().getServerOptions().completeUniverseTutorials)for(int id:data.tutorialGuides())if(!progress.policyCompletedGuides.contains(id))progress.policyCompletedGuides.add(id);}
    public List<Integer> availableShopBuffIds(){return data==null?List.of():data.buffs().stream().map(b->b.id).distinct().toList();}
    public List<Integer> availableCurioIds(){return data==null?List.of():data.miracles();}
    public List<Integer> availableFormulaIds(){return data==null?List.of():data.allFormulaIds();}
    public RogueTournGameData.Formula formulaDef(int id){return data==null?null:data.formula(id);}
    public RogueTournProgress getProgress(){return progress;}
    public void saveRun(){synchronized(player){var r=progress.run;if(r!=null&&owns(r))checkpointActors(r);player.save();}}
    public byte[] query(){synchronized(player){return NativeRogueTourn4752.query(data,progress);}}

    public void restore(){synchronized(player){
        var r=progress.run;
        if(r==null||!r.inScene||player.getInstance()!=null)return;
        if(data!=null&&validRun(r)&&r.room().entranceId==player.getEntryId()){activate(r,false);return;}
        // Keep the suspended run/claims/archive intact when resources or roster no longer resolve.
        // Loading an unbound Rogue floor through the normal loader would expose every room block.
        r.inScene=false;player.getLineupManager().setCurrentExtraLineup(0,false);
        var entry=GameData.getMapEntranceExcelMap().get(player.getEntryId());
        var plane=entry==null?null:GameData.getMazePlaneExcelMap().get(entry.getPlaneID());
        if(plane!=null&&plane.getPlaneType()==emu.lunarcore.game.enums.PlaneType.Rogue&&returnValid(r))returnScene(r);
        player.save();
    }}
    public byte[] start(NativeRogueTourn4752.Start request){synchronized(player){
        if(data==null)return NativeRogueTourn4752.startResponse(CLOSED,null,null);
        if(player.isInBattle()||player.getInstance()!=null||progress.run!=null&&progress.run.inScene)return NativeRogueTourn4752.startResponse(FAIL,null,null);
        // Type6 is the current client's owned upgrade-available wrapper, not a trial/assist avatar.
        // Resolve both owned input variants through the same GameAvatar ownership and alias checks.
        List<Integer> roster=new ArrayList<>();for(var a:request.avatars()){if((a.type()!=3&&a.type()!=6)||a.id()<=0||player.getAvatarById(a.id())==null||roster.contains(a.id()))return NativeRogueTourn4752.startResponse(FAIL,null,null);roster.add(a.id());}
        if(!validRoster(roster))return NativeRogueTourn4752.startResponse(FAIL,null,null);
        RogueTournProgress.Run run;
        try{run=data.createRun(request.area(),roster,new java.security.SecureRandom().nextLong());}catch(IllegalStateException|ArithmeticException failure){LunarCore.getLogger().warn("DU start unresolved area={} reason={}",request.area(),failure.getMessage());return NativeRogueTourn4752.startResponse(CLOSED,null,null);}
        if(run==null)return NativeRogueTourn4752.startResponse(CLOSED,null,null);
        if(data.area(run.areaId).guide())RogueTournRunState.openFormula(run,data.epicFormulas());
        else RogueTournRunState.openStyle(run,data.style(progress.selectedStyle));
        run.returnEntryId=player.getEntryId();run.returnPos=player.getPos().clone();run.returnRot=player.getRot().clone();
        // Every referenced room is resolved before the old suspended run is replaced.
        var previous=progress.run;var snapshot=new LineupSnapshot(roster);progress.run=run;run.inScene=true;activate(run,true);
        if(!enterRoomScene(run)){snapshot.restore();progress.run=previous;player.save();return NativeRogueTourn4752.startResponse(FAIL,null,null);}
        player.save();send(CmdId.RogueTournLevelInfoUpdateScNotify,NativeRogueTourn4752.levelNotify(run));send(CmdId.SyncRogueCommonPendingActionScNotify,NativeRogueTourn4752.pendingNotify(run));
        send(CmdId.SyncRogueCommonActionResultScNotify,NativeRogueTourn4752.roomRegistrations(run));
        return NativeRogueTourn4752.startResponse(0,run,NativeRogueTourn4752.enterInfo(player));
    }}
    public byte[] enter(){synchronized(player){var r=progress.run;if(data==null||!validRun(r)||player.isInBattle()||player.getInstance()!=null&&!(player.getInstance() instanceof RogueTournInstance))return NativeRogueTourn4752.enterResponse(FAIL,null,null);if(owns(r))return NativeRogueTourn4752.enterResponse(0,r,NativeRogueTourn4752.enterInfo(player));var snapshot=new LineupSnapshot(r.avatars);r.inScene=true;activate(r,false);if(!enterRoomScene(r)){snapshot.restore();return NativeRogueTourn4752.enterResponse(FAIL,null,null);}player.save();return NativeRogueTourn4752.enterResponse(0,r,NativeRogueTourn4752.enterInfo(player));}}
    public byte[] leave(){synchronized(player){var r=progress.run;if(!owns(r)||player.isInBattle())return NativeRogueTourn4752.sceneResponse(6,9,FAIL,null);if(!returnValid(r))return NativeRogueTourn4752.sceneResponse(6,9,FAIL,null);int oldExtra=player.getLineupManager().getCurrentExtraIndex();player.getLineupManager().setCurrentExtraLineup(0,false);if(!returnScene(r)){player.getLineupManager().setCurrentExtraLineup(oldExtra,false);return NativeRogueTourn4752.sceneResponse(6,9,FAIL,null);}checkpointActors(r);suspend(r);player.save();send(CmdId.SyncServerSceneChangeNotify,new byte[0]);return NativeRogueTourn4752.sceneResponse(6,9,0,NativeRogueTourn4752.enterInfo(player));}}
    private boolean validRoster(List<Integer> roster){if(roster==null||roster.isEmpty()||roster.size()>4||new HashSet<>(roster).size()!=roster.size())return false;Set<emu.lunarcore.game.avatar.GameAvatar> actors=new HashSet<>();for(int id:roster){var avatar=player.getAvatarById(id);if(id<=0||avatar==null||!actors.add(avatar))return false;}return true;}
    private boolean validRun(RogueTournProgress.Run r){return r!=null&&data!=null&&data.policyId.equals(r.policyId)&&data.area(r.areaId)!=null&&r.room()!=null&&validRoster(r.avatars)&&validActors(r)&&(!r.room().monsters.isEmpty()||data.area(r.areaId).guide()&&r.room().guideSetup&&r.room().type==14&&r.room().compositionType==22);}
    private boolean validActors(RogueTournProgress.Run r){if(r.actors==null||r.actors.size()!=r.avatars.size())return false;Set<Integer> ids=new HashSet<>();for(var actor:r.actors)if(actor==null||!r.avatars.contains(actor.id)||!ids.add(actor.id)||actor.hp<0||actor.hp>10000||actor.sp<0||actor.sp>player.getAvatarById(actor.id).getMaxSp())return false;return true;}
    private void activate(RogueTournProgress.Run r,boolean fresh){
        var lineup=player.getLineupManager().getExtraLineupByType(LINEUP);lineup.replace(r.avatars);lineup.setMp(Math.max(0,Math.min(r.savedMp,lineup.getMaxMp())));
        if(fresh)lineup.forEachAvatar(a->{a.setCurrentHp(lineup,10000);a.setCurrentSp(lineup,a.getMaxSp()/2);a.save();});
        else for(var actor:r.actors){var avatar=player.getAvatarById(actor.id);avatar.setCurrentHp(lineup,actor.hp);avatar.setCurrentSp(lineup,actor.sp);avatar.save();}
        lineup.save();player.getLineupManager().setCurrentExtraLineup(LINEUP,false);if(!(player.getInstance() instanceof RogueTournInstance i)||i.getRun()!=r)player.setInstance(new RogueTournInstance(player,this,r));
        if(fresh)checkpointActors(r);
    }
    private void checkpointActors(RogueTournProgress.Run r){var lineup=player.getLineupManager().getExtraLineupByType(LINEUP);List<RogueTournProgress.Actor> actors=new ArrayList<>();for(int id:r.avatars){var avatar=player.getAvatarById(id);if(avatar==null)return;var actor=new RogueTournProgress.Actor();actor.id=id;actor.hp=avatar.getCurrentHp(lineup);actor.sp=avatar.getCurrentSp(lineup);actors.add(actor);}r.savedMp=lineup.getMp();r.actors=actors;}
    private boolean enterRoomScene(RogueTournProgress.Run r){var room=r.room();if(room==null)return false;var scene=player.getScene();
        if(scene!=null&&scene.getPlaneId()==room.planeId&&scene.getFloorId()==room.floorId&&scene.getEntityLoader() instanceof RogueTournEntityLoader loader){loader.swap(scene,room);player.getPos().set(room.pos);player.getRot().set(room.rot);if(room.status==3)RogueTournEntityLoader.openDoors(scene);return true;}
        boolean ok=player.loadScene(room.planeId,room.floorId,room.entranceId,room.pos,room.rot,false);if(ok&&room.status==3)RogueTournEntityLoader.openDoors(player.getScene());return ok;
    }
    private void pushScene(){player.getSession().send(CmdId.SyncServerSceneChangeNotify);player.sendPacket(new PacketEnterSceneByServerScNotify(player));}
    private boolean returnValid(RogueTournProgress.Run r){var e=GameData.getMapEntranceExcelMap().get(r.returnEntryId);return e!=null&&GameData.getFloorInfo(e.getPlaneID(),e.getFloorID())!=null;}
    private boolean returnScene(RogueTournProgress.Run r){var e=GameData.getMapEntranceExcelMap().get(r.returnEntryId);return e!=null&&player.loadScene(e.getPlaneID(),e.getFloorID(),e.getId(),r.returnPos,r.returnRot,false);}
    private void suspend(RogueTournProgress.Run r){r.inScene=false;player.setInstance(null);player.getLineupManager().setCurrentExtraLineup(0,false);}
    public void onInstanceLeave(RogueTournProgress.Run r){synchronized(player){if(!committingExit&&progress.run==r){if(r.inScene&&player.getLineupManager().getCurrentExtraIndex()==LINEUP)checkpointActors(r);r.inScene=false;player.save();}}}

    public void onBattleFinish(Battle battle,BattleEndStatus result){synchronized(player){var r=progress.run;if(!owns(r)||r.status!=1||player.getScene()==null||!(player.getScene().getEntityLoader() instanceof RogueTournEntityLoader))return;checkpointActors(r);
        if(result!=BattleEndStatus.BATTLE_END_WIN){player.save();return;}
        completeDefeats(battle.getNpcMonsters());
    }}
    public void onAdventureMonstersDefeated(List<EntityMonster> monsters){synchronized(player){
        if(!player.isInBattle())completeDefeats(monsters);
    }}
    private void completeDefeats(Collection<EntityMonster> monsters){
        var r=progress.run;var scene=player.getScene();
        if(!owns(r)||r.status!=1||r.room()==null||scene==null||!(scene.getEntityLoader() instanceof RogueTournEntityLoader)
                ||r.room().planeId!=scene.getPlaneId()||r.room().floorId!=scene.getFloorId())return;
        var ids=monsters.stream().filter(m->m!=null&&m.getScene()==scene&&!m.isAlive()
                &&r.room().monsters.stream().anyMatch(slot->slot.groupId==m.getGroupId()&&slot.configId==m.getInstId()
                    &&slot.npcId==m.getExcel().getId()&&slot.stageId==m.getStageId())).map(EntityMonster::getInstId).toList();
        int earned=RogueTournRunState.recordVictory(r,ids,data.coinPerMonster);if(earned==0){player.save();return;}
        checkpointActors(r); // Technique costs must be checkpointed even though no battle result is produced.
        progress.permanentTalentPoints=Math.addExact(progress.permanentTalentPoints,r.room().status==3?60:20);
        progress.seasonTalentPoints=Math.addExact(progress.seasonTalentPoints,r.room().status==3?40:15);
        if(r.room().status==3&&r.room().type==3&&data!=null&&!data.miracles().isEmpty()){
            if(r.miracles==null)r.miracles=new ArrayList<>();
            var pool=data.miracles().stream().filter(mid->!r.miracles.contains(mid)).toList();
            if(!pool.isEmpty()){
                int mid=pool.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(pool.size()));
                r.miracles.add(mid);
                if(!progress.discoveredMiracles.contains(mid))progress.discoveredMiracles.add(mid);
            }
        }
        r.owedBuffDrafts=Math.incrementExact(r.owedBuffDrafts);RogueTournRunState.openBuffDraft(r,data.buffs());player.save();send(CmdId.RogueTournLevelInfoUpdateScNotify,NativeRogueTourn4752.levelNotify(r));send(CmdId.SyncRogueCommonPendingActionScNotify,NativeRogueTourn4752.pendingNotify(r));
        if(r.room().status==3)RogueTournEntityLoader.openDoors(player.getScene());
        if(r.status==2){send(CmdId.RogueTournLevelInfoUpdateScNotify,NativeRogueTourn4752.levelNotify(r));send(CmdId.RogueTournLevelInfoUpdateScNotify,NativeRogueTourn4752.levelNotify(r));}
    }
    public byte[] triggerRoomSelect(){synchronized(player){var r=progress.run;if(!owns(r))return NativeRogueTourn4752.ret(2,FAIL);boolean ready=r.room().status==3;if(ready&&r.pending==null)RogueTournRunState.openExit(r);player.save();send(CmdId.SyncRogueCommonPendingActionScNotify,NativeRogueTourn4752.pendingNotify(r));return NativeRogueTourn4752.ret(2,ready?0:FAIL);}}
    public byte[] enterRoom(int index){synchronized(player){var r=progress.run;if(!owns(r)||player.isInBattle())return NativeRogueTourn4752.sceneResponse(15,7,FAIL,null);var next=RogueTournRunState.next(r);if(next==null||index!=0&&index!=next.index)return NativeRogueTourn4752.sceneResponse(15,7,FAIL,null);var checkpoint=new RunPosition(r);if(r.pending==null)RogueTournRunState.openExit(r);if(r.pending==null||!RogueTournRunState.advance(r,r.pending.queue,next.uniqueId)||!enterRoomScene(r)){checkpoint.restore();return NativeRogueTourn4752.sceneResponse(15,7,FAIL,null);}player.save();send(CmdId.RogueTournLevelInfoUpdateScNotify,NativeRogueTourn4752.levelNotify(r));return NativeRogueTourn4752.sceneResponse(15,7,0,NativeRogueTourn4752.enterInfo(player));}}
    public byte[] enterLayer(){synchronized(player){var r=progress.run;if(!owns(r)||player.isInBattle()||r.layer().currentRoom!=r.layer().rooms.size()||r.currentLayer>=r.layers.size())return NativeRogueTourn4752.sceneResponse(2,14,FAIL,null);var checkpoint=new RunPosition(r);var next=RogueTournRunState.next(r);if(r.pending==null)RogueTournRunState.openExit(r);if(r.pending==null||!RogueTournRunState.advance(r,r.pending.queue,next.uniqueId)||!enterRoomScene(r)){checkpoint.restore();return NativeRogueTourn4752.sceneResponse(2,14,FAIL,null);}player.save();send(CmdId.RogueTournLevelInfoUpdateScNotify,NativeRogueTourn4752.levelNotify(r));return NativeRogueTourn4752.sceneResponse(2,14,0,NativeRogueTourn4752.enterInfo(player));}}
    public byte[] handleCommon(byte[] body)throws IOException{synchronized(player){var r=progress.run;if(!owns(r))return null;var selection=NativeRogueTourn4752.selection(body);emu.lunarcore.LunarCore.getLogger().debug("DU common uid={} queue={} buff={} formula={} style={} room={} preset={} pendingKind={} pendingQueue={} next={} layer={} slot={}",player.getUid(),selection.queue(),selection.buffId(),selection.formulaId(),selection.styleId(),selection.roomId(),selection.presetId(),r.pending==null?0:r.pending.kind,r.pending==null?0:r.pending.queue,r.pending==null?0:r.pending.nextRoom,r.currentLayer,r.layer()==null?0:r.layer().currentRoom);if(!selection.supported())return NativeRogueTourn4752.selectionResponse(selection.queue(),CLOSED);if(player.isInBattle())return NativeRogueTourn4752.selectionResponse(selection.queue(),FAIL);
        if(selection.buffId()>0){
            var p=r.pending;if(p==null||p.kind!=1)return NativeRogueTourn4752.selectionResponse(selection.queue(),FAIL);
            var selected=p.offers.stream().filter(b->b.id==selection.buffId()).findFirst().orElse(null);
            if(!RogueTournRunState.selectBuff(progress,selection.queue(),selection.buffId()))return NativeRogueTourn4752.selectionResponse(selection.queue(),FAIL);
            if(r.owedBuffDrafts>0)r.owedBuffDrafts--;
            if(r.owedBuffDrafts>0)RogueTournRunState.openBuffDraft(r,data.buffs());
            refreshFormulaState(r);player.save();
            send(CmdId.SyncEntityBuffChangeListScNotify,NativeRogueTourn4752.buffGrant(selected));
            send(CmdId.SyncRogueCommonActionResultScNotify,NativeRogueTourn4752.buffResult(selected,selection.queue()));
            send(CmdId.SyncRogueCommonActionResultScNotify,NativeRogueTourn4752.buffTypesResult(data.buffTypeCounts(r),selection.queue()));
            for(var formula:r.formulas)send(CmdId.SyncRogueCommonActionResultScNotify,NativeRogueTourn4752.formulaResult(formula,selection.queue()));
            send(CmdId.SyncRogueCommonPendingActionScNotify,NativeRogueTourn4752.pendingNotify(r));
            return NativeRogueTourn4752.selectionResponse(selection.queue(),0);
        }
        if(selection.formulaId()>0){if(!RogueTournRunState.selectFormula(progress,selection.queue(),data.formula(selection.formulaId())))return NativeRogueTourn4752.selectionResponse(selection.queue(),FAIL);if(r.owedBuffDrafts>0)RogueTournRunState.openBuffDraft(r,data.buffs());refreshFormulaState(r);player.save();send(CmdId.SyncRogueCommonActionResultScNotify,NativeRogueTourn4752.formulaResult(r.formulas.get(r.formulas.size()-1),selection.queue()));if(r.room().status==3)RogueTournEntityLoader.openDoors(player.getScene());send(CmdId.RogueTournLevelInfoUpdateScNotify,NativeRogueTourn4752.levelNotify(r));send(CmdId.SyncRogueCommonPendingActionScNotify,NativeRogueTourn4752.pendingNotify(r));return NativeRogueTourn4752.selectionResponse(selection.queue(),0);}
        if(selection.styleId()>0){if(!RogueTournRunState.selectStyle(progress,selection.queue(),selection.styleId()))return NativeRogueTourn4752.selectionResponse(selection.queue(),FAIL);RogueTournRunState.openFormula(r,data.epicFormulas());player.save();send(CmdId.SyncRogueCommonActionResultScNotify,NativeRogueTourn4752.styleResult(r.personaStyle,selection.queue()));send(CmdId.SyncRogueCommonPendingActionScNotify,NativeRogueTourn4752.pendingNotify(r));return NativeRogueTourn4752.selectionResponse(selection.queue(),0);}
        var checkpoint=new RunPosition(r);if(!RogueTournRunState.advance(r,selection.queue(),selection.roomId()))return NativeRogueTourn4752.selectionResponse(selection.queue(),FAIL);
        if(!enterRoomScene(r)){checkpoint.restore();return NativeRogueTourn4752.selectionResponse(selection.queue(),FAIL);}player.save();send(CmdId.RogueTournLevelInfoUpdateScNotify,NativeRogueTourn4752.levelNotify(r));pushScene();send(CmdId.SyncRogueCommonActionResultScNotify,NativeRogueTourn4752.sceneResult(player,selection.queue()));send(CmdId.SyncRogueCommonPendingActionScNotify,NativeRogueTourn4752.pendingNotify(r));return NativeRogueTourn4752.selectionResponse(selection.queue(),0);
    }}
    private boolean owns(RogueTournProgress.Run r){return r!=null&&r.inScene&&player.getInstance() instanceof RogueTournInstance i&&i.getRun()==r;}
    private void refreshFormulaState(RogueTournProgress.Run r){for(var f:r.formulas)f.active=data.formulaActive(r,f.id);}
    public void applyFormulaBattleBuffs(Battle battle){synchronized(player){var r=progress.run;if(r==null||!owns(r))return;refreshFormulaState(r);for(var f:r.formulas)if(f.active&&f.mazeBuffId>0)battle.addBuff(new MazeBuff(f.mazeBuffId,1,-1,-1));}}

    private boolean canSettle(RogueTournProgress.Run r) {
        return data!=null&&r!=null&&(r.status==1||r.status==2)&&data.policyId.equals(r.policyId)
            &&data.area(r.areaId)!=null&&r.room()!=null&&!player.isInBattle()&&player.getScene()!=null
            &&(player.getInstance()==null||owns(r));
    }
    private boolean completed(RogueTournProgress.Run r) {
        return r.status==2&&r.isLastRoom()&&!r.layers.isEmpty()
            &&r.layers.stream().allMatch(layer->!layer.rooms.isEmpty()&&layer.rooms.stream().allMatch(room->room.status==3));
    }
    /**
     * RogueTournGetSettleInfoCsReq (withScene=false) is read-only preview.
     * RogueTournSettleCsReq (withScene=true):
     *   - For incomplete/mid-run quits (!completed(r)), the 4.7.52 client disposes its DU run on
     *     RogueTournSettleScRsp and returns to IDCMACCPCBH without sending RogueTournConfirmSettleCsReq.
     *     Commit the quit immediately, exit DU to the saved lobby scene, and return that lobby scene.
     *   - For completed runs (boss cleared), keep preview semantics so RogueTournConfirmSettleCsReq
     *     can persist the player's chosen Ornament Extraction Save File (slot/name).
     */
    public byte[] settle(boolean withScene){synchronized(player){
        int retField=withScene?7:3,payloadField=withScene?10:12;
        var r=progress.run;int score,gain,total;
        if(r==null&&progress.lastSettlement!=null&&progress.lastSettlement.run!=null&&player.getInstance()==null&&!player.isInBattle()&&player.getScene()!=null){
            var receipt=progress.lastSettlement;r=receipt.run;score=receipt.score;gain=receipt.expGain;total=receipt.totalExp;
            return NativeRogueTourn4752.settleResponse(retField,0,payloadField,NativeRogueTourn4752.settlePayload(r,score,gain,total),3,withScene?NativeRogueTourn4752.enterInfo(player):null);
        }
        if(!canSettle(r))return NativeRogueTourn4752.ret(retField,data==null?CLOSED:FAIL);
        score=RogueTournRunState.score(r,data.scorePerRoom);gain=Math.multiplyExact(score,data.expPerScore);total=Math.addExact(progress.exp,gain);
        previewedRun=r.transNo;
        if(withScene&&!completed(r)){
            var saved=SNAPSHOTS.fromJson(SNAPSHOTS.toJson(r),RogueTournProgress.Run.class);
            boolean wasInScene=owns(r);
            if(wasInScene)checkpointActors(saved);
            saved.inScene=false;saved.status=3;saved.pending=null;saved.owedBuffDrafts=0;
            var receipt=new RogueTournProgress.SettlementReceipt();
            receipt.requestedArea=r.areaId;receipt.requestedSlot=0;receipt.requestedName="";
            receipt.settledDirectly=true;receipt.score=score;receipt.expGain=gain;receipt.totalExp=total;receipt.run=saved;
            int oldExp=progress.exp,oldExtra=player.getLineupManager().getCurrentExtraIndex();
            var oldInstance=player.getInstance();var oldReceipt=progress.lastSettlement;
            boolean committed=false;
            try{
                committingExit=true;
                player.setInstance(null);
                player.getLineupManager().setCurrentExtraLineup(0,false,false);
                progress.exp=total;progress.run=null;progress.lastSettlement=receipt;
                if(wasInScene){
                    var entrance=resolveSafeReturnEntrance(r);
                    if(entrance==null||!player.loadSceneAndSave(entrance.getPlaneID(),entrance.getFloorID(),entrance.getId(),
                            entrance.getId()==r.returnEntryId?saved.returnPos:null,
                            entrance.getId()==r.returnEntryId?saved.returnRot:null)){
                        return NativeRogueTourn4752.ret(retField,FAIL);
                    }
                }else{
                    player.save();
                }
                committed=true;
            }finally{
                if(!committed){
                    progress.exp=oldExp;progress.run=r;progress.lastSettlement=oldReceipt;
                    player.getLineupManager().setCurrentExtraLineup(oldExtra,false,false);
                    player.setInstance(oldInstance);
                }
                committingExit=false;
            }
            if(wasInScene)send(CmdId.SyncServerSceneChangeNotify,new byte[0]);
            if(gain>0)send(CmdId.RogueTournExpNotify,NativeRogueTourn4752.expNotify(total));
            return NativeRogueTourn4752.settleResponse(retField,0,payloadField,NativeRogueTourn4752.settlePayload(saved,score,gain,total),3,NativeRogueTourn4752.enterInfo(player));
        }
        return NativeRogueTourn4752.settleResponse(retField,0,payloadField,NativeRogueTourn4752.settlePayload(r,score,gain,total),3,withScene?NativeRogueTourn4752.enterInfo(player):null);
    }}
    private emu.lunarcore.data.excel.MapEntranceExcel resolveSafeReturnEntrance(RogueTournProgress.Run r){
        for(int entryId:new int[]{r.returnEntryId,1034102,100000103,100000101}){
            if(entryId<=0)continue;
            var e=GameData.getMapEntranceExcelMap().get(entryId);
            if(e==null||GameData.getFloorInfo(e.getPlaneID(),e.getFloorID())==null)continue;
            var plane=GameData.getMazePlaneExcelMap().get(e.getPlaneID());
            if(plane==null||plane.getPlaneType()==emu.lunarcore.game.enums.PlaneType.Rogue
                    ||plane.getPlaneType()==emu.lunarcore.game.enums.PlaneType.Challenge
                    ||plane.getPlaneType()==emu.lunarcore.game.enums.PlaneType.TrialActivity)continue;
            return e;
        }
        return null;
    }
    public byte[] confirm(NativeRogueTourn4752.Confirm request){synchronized(player){
        var r=progress.run;String name=request.name()==null?"":request.name();
        if(request.slot()<0||request.slot()>4||name.length()>24)return NativeRogueTourn4752.confirmResponse(FAIL,null,null);
        if(r==null){
            var receipt=progress.lastSettlement;
            if(receipt==null||player.getInstance()!=null||player.isInBattle()||player.getScene()==null)return NativeRogueTourn4752.confirmResponse(FAIL,null,null);
            if(receipt.settledDirectly&&(request.area()==0||receipt.run!=null&&request.area()==receipt.run.areaId)){
                return NativeRogueTourn4752.confirmResponse(0,NativeRogueTourn4752.enterInfo(player),receipt.archive);
            }
            if(receipt.requestedArea!=request.area()||receipt.requestedSlot!=request.slot()||!receipt.requestedName.equals(name))return NativeRogueTourn4752.confirmResponse(FAIL,null,null);
            return NativeRogueTourn4752.confirmResponse(0,NativeRogueTourn4752.enterInfo(player),receipt.archive);
        }
        if(!canSettle(r)||request.area()!=0&&request.area()!=r.areaId||!returnValid(r)
                ||r.status==1&&(previewedRun.isEmpty()||!previewedRun.equals(r.transNo)))return NativeRogueTourn4752.confirmResponse(FAIL,null,null);
        var entrance=GameData.getMapEntranceExcelMap().get(r.returnEntryId);
        var plane=GameData.getMazePlaneExcelMap().get(entrance.getPlaneID());
        if(plane==null||plane.getPlaneType()==emu.lunarcore.game.enums.PlaneType.Rogue
                ||plane.getPlaneType()==emu.lunarcore.game.enums.PlaneType.Challenge||plane.getPlaneType()==emu.lunarcore.game.enums.PlaneType.TrialActivity)
            return NativeRogueTourn4752.confirmResponse(FAIL,null,null);
        boolean cleared=completed(r);int slot=request.slot();
        if(cleared&&slot==0){slot=1;while(slot<=4){int s=slot;if(progress.archives.stream().noneMatch(a->a.slot==s))break;slot++;}if(slot>4)return NativeRogueTourn4752.confirmResponse(FAIL,null,null);}
        int score=RogueTournRunState.score(r,data.scorePerRoom),gain=Math.multiplyExact(score,data.expPerScore),total=Math.addExact(progress.exp,gain);
        var saved=SNAPSHOTS.fromJson(SNAPSHOTS.toJson(r),RogueTournProgress.Run.class);
        if(owns(r))checkpointActors(saved);
        saved.inScene=false;saved.status=3;saved.pending=null;saved.owedBuffDrafts=0;
        RogueTournProgress.Archive archive=null;
        var archives=new ArrayList<>(progress.archives);var completedAreas=new ArrayList<>(progress.completedAreas);
        // A quit is not an area clear or an Ornament save: only completed routes create an archive.
        if(cleared){archive=new RogueTournProgress.Archive();archive.slot=slot;archive.name=name;archive.time=System.currentTimeMillis()/1000;archive.score=score;archive.expGain=gain;archive.run=saved;
            int s=slot;archives.removeIf(a->a.slot==s);archives.add(archive);if(!completedAreas.contains(r.areaId))completedAreas.add(r.areaId);}
        var receipt=new RogueTournProgress.SettlementReceipt();receipt.requestedArea=request.area();receipt.requestedSlot=request.slot();receipt.requestedName=name;
        receipt.score=score;receipt.expGain=gain;receipt.totalExp=total;receipt.run=saved;receipt.archive=archive;
        int oldExp=progress.exp,oldExtra=player.getLineupManager().getCurrentExtraIndex();var oldInstance=player.getInstance();
        var oldArchives=progress.archives;var oldCompleted=progress.completedAreas;var oldReceipt=progress.lastSettlement;
        boolean committed=false;
        try{
            committingExit=true;player.setInstance(null);player.getLineupManager().setCurrentExtraLineup(0,false,false);
            progress.exp=total;progress.archives=archives;progress.completedAreas=completedAreas;progress.run=null;progress.lastSettlement=receipt;
            if(!player.loadSceneAndSave(entrance.getPlaneID(),entrance.getFloorID(),entrance.getId(),saved.returnPos,saved.returnRot))return NativeRogueTourn4752.confirmResponse(FAIL,null,null);
            committed=true;
        }finally{
            if(!committed){progress.exp=oldExp;progress.archives=oldArchives;progress.completedAreas=oldCompleted;progress.run=r;progress.lastSettlement=oldReceipt;
                player.getLineupManager().setCurrentExtraLineup(oldExtra,false,false);player.setInstance(oldInstance);}
            committingExit=false;
        }
        send(CmdId.SyncServerSceneChangeNotify,new byte[0]);
        if(gain>0)send(CmdId.RogueTournExpNotify,NativeRogueTourn4752.expNotify(total));
        return NativeRogueTourn4752.confirmResponse(0,NativeRogueTourn4752.enterInfo(player),archive);
    }}
    public byte[] archives(){synchronized(player){return NativeRogueTourn4752.archives(progress);}}
    public byte[] takeExpRewards(NativeRogueTourn4752.ExpClaim request){synchronized(player){if(data==null||request.main()!=3)return NativeRogueTourn4752.expResponse(FAIL,progress.exp,List.of(),new byte[0]);var rewards=new ItemParamMap();List<Integer> paid=new ArrayList<>(),keys=new ArrayList<>();
        for(int level:new LinkedHashSet<>(request.levels())){var row=data.reward(request.main(),level);if(row==null||progress.claimedExpRewards.contains(row.key())||row.exp()>progress.exp)continue;var reward=GameData.getRewardExcelMap().get(row.reward());if(reward==null||reward.getRewards()==null||reward.getRewards().isEmpty())return NativeRogueTourn4752.expResponse(FAIL,progress.exp,List.of(),new byte[0]);for(var item:reward.getRewards().int2IntEntrySet()){var excel=GameData.getItemExcelMap().get(item.getIntKey());if(excel==null||excel.getItemMainType()==null||excel.getItemMainType()==ItemMainType.Unknown||item.getIntValue()<=0)return NativeRogueTourn4752.expResponse(FAIL,progress.exp,List.of(),new byte[0]);rewards.put(item.getIntKey(),Math.addExact(rewards.get(item.getIntKey()),item.getIntValue()));}paid.add(level);keys.add(row.key());}
        if(paid.isEmpty())return NativeRogueTourn4752.expResponse(0,progress.exp,List.of(),new byte[0]);progress.claimedExpRewards.addAll(keys);player.save();var items=player.getInventory().addItems(rewards);player.save();var list=ItemList.newInstance();for(var item:items)list.addItemList(item.toProto());return NativeRogueTourn4752.expResponse(0,progress.exp,paid,list.toByteArray());
    }}

    // ---- Archive Management (6019/6011, 6029/6032) ----
    public byte[] renameArchive(int slot,String name){synchronized(player){
        String clean=name==null?"":name.trim();
        if(slot<=0||slot>4||clean.isEmpty()||clean.length()>24)return NativeRogueTourn4752.renameArchiveRsp(FAIL,slot,clean);
        var target=progress.archives.stream().filter(a->a.slot==slot).findFirst().orElse(null);
        if(target==null)return NativeRogueTourn4752.renameArchiveRsp(FAIL,slot,clean);
        target.name=clean;player.save();
        return NativeRogueTourn4752.renameArchiveRsp(0,slot,clean);
    }}
    public byte[] deleteArchive(int slot){synchronized(player){
        if(slot<=0||slot>4||!progress.archives.removeIf(a->a.slot==slot))return NativeRogueTourn4752.deleteArchiveRsp(FAIL,slot);
        player.save();
        return NativeRogueTourn4752.deleteArchiveRsp(0,slot);
    }}

    // ---- Build Reference Management (6078/6077, 6099/6057, 6094/6065, 6021/6092) ----
    public byte[] allBuildRefs(){synchronized(player){return NativeRogueTourn4752.buildReferences(progress);}}
    public byte[] saveBuildRef(NativeRogueTourn4752.SaveBuildRefReq req){synchronized(player){
        String clean=req.name()==null?"":req.name().trim();
        if(clean.length()>24||req.payload().length>16384)return NativeRogueTourn4752.saveBuildRefRsp(FAIL,req.slot(),clean);
        int slot=req.slot();
        if(slot<=0){slot=1;while(slot<=10){int s=slot;if(progress.buildRefs.stream().noneMatch(b->b.slot==s))break;slot++;}if(slot>10)return NativeRogueTourn4752.saveBuildRefRsp(FAIL,0,clean);}
        long now=System.currentTimeMillis()/1000;
        int finalSlot=slot;
        var existing=progress.buildRefs.stream().filter(b->b.slot==finalSlot).findFirst().orElse(null);
        if(existing==null){existing=new RogueTournProgress.BuildRef();existing.slot=slot;existing.createdAt=now;progress.buildRefs.add(existing);}
        existing.name=clean;existing.updatedAt=now;existing.payload=req.payload().clone();
        player.save();
        return NativeRogueTourn4752.saveBuildRefRsp(0,slot,clean);
    }}
    public byte[] renameBuildRef(int slot,String name){synchronized(player){
        String clean=name==null?"":name.trim();
        if(clean.isEmpty()||clean.length()>24)return NativeRogueTourn4752.renameBuildRefRsp(FAIL,slot,clean);
        var ref=progress.buildRefs.stream().filter(b->b.slot==slot).findFirst().orElse(null);
        if(ref==null)return NativeRogueTourn4752.renameBuildRefRsp(FAIL,slot,clean);
        ref.name=clean;ref.updatedAt=System.currentTimeMillis()/1000;player.save();
        return NativeRogueTourn4752.renameBuildRefRsp(0,slot,clean);
    }}
    public byte[] deleteBuildRefs(List<Integer> slots){synchronized(player){
        var removed=new ArrayList<Integer>();
        for(int s:new LinkedHashSet<>(slots))if(progress.buildRefs.removeIf(b->b.slot==s))removed.add(s);
        if(!removed.isEmpty())player.save();
        return NativeRogueTourn4752.deleteBuildRefRsp(0,removed);
    }}

    // ---- Permanent & Season Talent Trees (6075/6067, 6064/6055, 6053/6048, 6034/6025, 6018/6058) ----
    private int matCount(int id){var m=player.getInventory().getMaterialByItemId(id);return m==null?0:m.getCount();}
    private boolean spendMat(int id,int cost){var m=player.getInventory().getMaterialByItemId(id);return m!=null&&m.getCount()>=cost&&player.getInventory().removeItem(m,cost);}
    private int totalPermanentPoints(){return Math.addExact(Math.max(0,progress.permanentTalentPoints),Math.max(0,matCount(281018)));}
    private int totalSeasonPoints(){return Math.addExact(Math.max(0,progress.seasonTalentPoints),Math.max(0,matCount(281030)));}
    public byte[] getPermanentTalentInfo(){synchronized(player){return NativeRogueTourn4752.permanentTalentsRsp(11,1,0,data,progress,totalPermanentPoints());}}
    public byte[] enablePermanentTalent(int talentId){synchronized(player){
        var def=data==null?null:data.permanentTalents().get(talentId);
        if(def==null||progress.permanentTalents.contains(talentId)||(!def.prereqs().isEmpty()&&def.prereqs().stream().noneMatch(progress.permanentTalents::contains)))
            return NativeRogueTourn4752.permanentTalentsRsp(3,1,FAIL,data,progress,totalPermanentPoints());
        if(progress.permanentTalentPoints>=def.cost()){progress.permanentTalentPoints-=def.cost();}
        else if(!spendMat(281018,def.cost()))return NativeRogueTourn4752.permanentTalentsRsp(3,1,FAIL,data,progress,totalPermanentPoints());
        progress.permanentTalents.add(talentId);player.save();
        return NativeRogueTourn4752.permanentTalentsRsp(3,1,0,data,progress,totalPermanentPoints());
    }}
    public byte[] resetPermanentTalents(){synchronized(player){
        int refund=0;
        if(data!=null)for(int id:progress.permanentTalents){var d=data.permanentTalents().get(id);if(d!=null)refund=Math.addExact(refund,d.cost());}
        progress.permanentTalents.clear();
        progress.permanentTalentPoints=Math.addExact(progress.permanentTalentPoints,refund);
        player.save();
        return NativeRogueTourn4752.permanentTalentsRsp(3,12,0,data,progress,totalPermanentPoints());
    }}
    public byte[] getSeasonTalentInfo(){synchronized(player){return NativeRogueTourn4752.seasonTalentsRsp(7,14,0,data,progress,totalSeasonPoints());}}
    public byte[] enableSeasonTalent(int talentId){synchronized(player){
        var def=data==null?null:data.seasonTalents().get(talentId);
        if(def==null||progress.seasonTalents.contains(talentId)||(!def.prereqs().isEmpty()&&def.prereqs().stream().noneMatch(progress.seasonTalents::contains)))
            return NativeRogueTourn4752.seasonTalentsRsp(6,13,FAIL,data,progress,totalSeasonPoints());
        if(progress.seasonTalentPoints>=def.cost()){progress.seasonTalentPoints-=def.cost();}
        else if(!spendMat(281030,def.cost()))return NativeRogueTourn4752.seasonTalentsRsp(6,13,FAIL,data,progress,totalSeasonPoints());
        progress.seasonTalents.add(talentId);player.save();
        return NativeRogueTourn4752.seasonTalentsRsp(6,13,0,data,progress,totalSeasonPoints());
    }}

    // ---- DU Avatar Revive (6052/6022) ----
    public byte[] reviveAvatars(){synchronized(player){
        var r=progress.run;if(!owns(r)||player.isInBattle())return NativeRogueTourn4752.reviveAvatarRsp(FAIL);
        int cost=80;if(r.coin<cost)return NativeRogueTourn4752.reviveAvatarRsp(FAIL);
        var lineup=player.getLineupManager().getExtraLineupByType(LINEUP);
        lineup.forEachAvatar(a->{a.setCurrentHp(lineup,10000);a.setCurrentSp(lineup,Math.max(a.getCurrentSp(lineup),a.getMaxSp()/2));a.save();});
        r.coin-=cost;checkpointActors(r);player.save();
        player.sendPacket(new emu.lunarcore.server.packet.send.PacketSyncLineupNotify(lineup));
        return NativeRogueTourn4752.reviveAvatarRsp(0);
    }}

    // ---- Super Reward Key / Ornament Drop Claim (6049/6080) ----
    public byte[] useSuperRewardKey(NativeRogueTourn4752.SuperKeyReq req){synchronized(player){
        var cocoon=data==null?null:data.cocoon(req.cocoonId(),req.difficulty());
        if(cocoon==null)return NativeRogueTourn4752.superKeyRsp(FAIL,null,null);
        int count=Math.min(6,Math.max(1,req.count()));
        var map=new ItemParamMap();
        map.put(2,2000*count);map.put(22,200*count);
        for(int i=0;i<count;i++){
            if(!cocoon.dropList().isEmpty()){
                int picked=cocoon.dropList().get(java.util.concurrent.ThreadLocalRandom.current().nextInt(cocoon.dropList().size()));
                if(GameData.getItemExcelMap().containsKey(picked))map.put(picked,Math.addExact(map.get(picked),1));
            }
        }
        var items=player.getInventory().addItems(map);player.save();
        byte[] encoded=emu.lunarcore.server.packet.NativeItemList4752.encode(items);
        return NativeRogueTourn4752.superKeyRsp(0,encoded,encoded);
    }}

    // ---- Ornament Extraction (Enter / ReEnter Stage / Leave / GetCurCocoonInfo) ----
    public byte[] getCurCocoonInfo(){synchronized(player){return NativeRogueTourn4752.curCocoonInfoRsp(progress.activeCocoon);}}
    public byte[] enterCocoonScene(NativeRogueTourn4752.CocoonEnterReq req){synchronized(player){
        var cocoon=data==null?null:data.cocoon(req.cocoonId(),req.difficulty());
        if(cocoon==null||player.isInBattle()||player.getInstance()!=null)return NativeRogueTourn4752.sceneResponse(9,14,FAIL,null);
        var session=new RogueTournProgress.CocoonSession();
        session.cocoonId=cocoon.id();session.difficulty=cocoon.difficulty();session.archiveSlot=req.archiveSlot();session.challengeCount=req.challengeCount();
        session.returnEntryId=player.getEntryId();session.returnPos=player.getPos().clone();session.returnRot=player.getRot().clone();
        session.avatars=req.avatarIds().isEmpty()?new ArrayList<>(player.getCurrentLineup().getAvatars()):new ArrayList<>(req.avatarIds());
        progress.activeCocoon=session;player.save();
        return NativeRogueTourn4752.sceneResponse(9,14,0,NativeRogueTourn4752.enterInfo(player));
    }}
    public byte[] reEnterCocoonStage(){synchronized(player){
        var s=progress.activeCocoon;var cocoon=s==null||data==null?null:data.cocoon(s.cocoonId,s.difficulty);
        if(cocoon==null||player.isInBattle())return NativeRogueTourn4752.cocoonBattleRsp(FAIL,null);
        var stage=GameData.getStageExcelMap().get(cocoon.stageId());
        if(stage==null)return NativeRogueTourn4752.cocoonBattleRsp(FAIL,null);
        var battle=new Battle(player,player.getCurrentLineup(),stage,false);
        battle.setWorldLevel(player.getWorldLevel());
        var archive=progress.archives.stream().filter(a->a.slot==s.archiveSlot).findFirst().orElse(null);
        if(archive!=null&&archive.run!=null){
            for(var b:archive.run.buffs)battle.addBuff(new MazeBuff(b.id,b.level,-1,-1));
            for(var f:archive.run.formulas)if(f.active&&f.mazeBuffId>0)battle.addBuff(new MazeBuff(f.mazeBuffId,1,-1,-1));
        }
        s.battleId=battle.getId();player.setBattle(battle);player.save();
        return NativeRogueTourn4752.cocoonBattleRsp(0,battle.toProto().toByteArray());
    }}
    public byte[] leaveCocoonScene(){synchronized(player){
        if(player.isInBattle())return NativeRogueTourn4752.sceneResponse(6,3,FAIL,null);
        progress.activeCocoon=null;player.save();
        return NativeRogueTourn4752.sceneResponse(6,3,0,NativeRogueTourn4752.enterInfo(player));
    }}
    private void send(int opcode,byte[] body){var packet=new BasePacket(opcode);packet.setData(body);player.sendPacket(packet);}
    private final class LineupSnapshot {
        final int extra=player.getLineupManager().getCurrentExtraIndex();final PlayerGameInstance instance=player.getInstance();final RogueTournProgress.Run prior=progress.run;final boolean inScene=prior!=null&&prior.inScene;
        final List<Integer> roster;final int leader,mp;final Map<Integer,int[]> hpSp=new HashMap<>();
        LineupSnapshot(List<Integer> incoming){var lineup=player.getLineupManager().getExtraLineupByType(LINEUP);roster=new ArrayList<>(lineup.getAvatars());leader=lineup.getLeader();mp=lineup.getMp();Set<Integer> affected=new HashSet<>(roster);affected.addAll(incoming);for(int id:affected){var a=player.getAvatarById(id);if(a!=null)hpSp.put(id,new int[]{a.getCurrentHp(lineup),a.getCurrentSp(lineup)});}}
        void restore(){player.setInstance(instance);if(prior!=null)prior.inScene=inScene;var lineup=player.getLineupManager().getExtraLineupByType(LINEUP);lineup.replace(roster);lineup.setLeader(leader);lineup.setMp(mp);for(var e:hpSp.entrySet()){var a=player.getAvatarById(e.getKey());a.setCurrentHp(lineup,e.getValue()[0]);a.setCurrentSp(lineup,e.getValue()[1]);a.save();}lineup.save();player.getLineupManager().setCurrentExtraLineup(extra,false);}
    }
    private static final class RunPosition {
        final RogueTournProgress.Run run;final int layer,version,seq;final RogueTournProgress.Pending pending;final List<int[]> positions=new ArrayList<>();
        RunPosition(RogueTournProgress.Run run){this.run=run;layer=run.currentLayer;version=run.sceneVersion;seq=run.actionSeq;pending=run.pending;for(var l:run.layers){positions.add(new int[]{l.currentRoom,l.status});for(var r:l.rooms)positions.add(new int[]{r.status});}}
        void restore(){run.currentLayer=layer;run.sceneVersion=version;run.actionSeq=seq;run.pending=pending;int i=0;for(var l:run.layers){var p=positions.get(i++);l.currentRoom=p[0];l.status=p[1];for(var r:l.rooms)r.status=positions.get(i++)[0];}}
    }
}
