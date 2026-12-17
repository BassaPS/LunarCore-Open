package emu.lunarcore.game.gridfight;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.gridfight4752.GridFightProtocol4752.*;
import us.hebi.quickbuf.ProtoMessage;
import emu.lunarcore.proto.gridfight4752.GridFightProtocol4752;
import static emu.lunarcore.game.gridfight.GridFightOpcodes.*;
import static emu.lunarcore.game.gridfight.GridFightEngine.*;

/** Per-player Currency Wars coordinator; board state never replaces an owned maze lineup. */
public final class GridFightManager {
    private final Player player;
    private final GridFightProgress progress;
    private GridFightEngine engine;
    private Object connection;
    private final LinkedHashMap<Integer, Replay> replies = new LinkedHashMap<>();
    private final List<Emission> pendingReplies = new ArrayList<>();
    private long timerRevision;
    private static final com.google.gson.Gson BOARD_JSON=new com.google.gson.Gson();
    private record Emission(int command, byte[] body) {}
    private record Replay(int command, byte[] request, List<Emission> emissions,long timerRevision) {}

    public GridFightManager(Player player) {
        this.player = player;
        this.progress = player.getGridFightProgress();
    }

    public void restoreBeforeScene() { synchronized(player) {
        // An interrupted battle is replayable from its saved preparation board. It is never an earned win/loss.
        if (progress.run != null && progress.run.phase == GridFightEngine.IN_BATTLE) {
            if(progress.run.battlePlanNode<0){
                // IN_BATTLE proves the saved waves belong to this node; ambiguous camp identity stays unresolved.
                GridFightBattlePlans.preparePreview(progress.run,engine());progress.run.battlePlanNode=progress.run.node;
            }
            progress.run.phase = GridFightEngine.PREPARING;
            progress.run.battleId = 0;
            persist();
        }
    
    }}

    public void persist() { synchronized(player) { player.save(); } }

    private GridFightEngine engine() { if(engine==null)engine=new GridFightEngine(GridFightCatalog.get());return engine; }
    public GridFightProgress getProgress() { return progress; }

    /** Called by the existing player tick and before every RPC; persist before publishing expiry. */
    public void onTick(long now) { synchronized(player) {
        if(player.getBattle()!=null||!GridFightInvestmentTimers.due(progress.run,now))return;
        pendingReplies.clear();
        try{
            if(change(()->GridFightInvestmentTimers.process(progress.run,engine(),now),0)!=0)
                throw new IllegalStateException("GridFight timer reconciliation failed");
            timerRevision++;
            for(var message:List.copyOf(pendingReplies))emit(message);
        }finally{pendingReplies.clear();}
    }}

    /** Explicit user-requested introduction skip. These are tutorial availability markers, not earned battle rewards. */
    public void applyUserRequestedTutorialSkip() { synchronized(player) {
        if(!emu.lunarcore.LunarCore.getConfig().getServerOptions().completeUniverseTutorials)return;
        boolean changed=false;var c=engine().data();
        for(int id:c.tutorials.keySet().stream().sorted().toList()){
            var rows=c.tutorialNodes.stream().filter(r->GridFightCatalog.number(r,"DivisionID")==id).toList();if(rows.isEmpty())continue;
            int completion=rows.stream().mapToInt(r->GridFightCatalog.number(r,"Unlock")).max().orElse(0);
            int task=rows.stream().mapToInt(r->GridFightCatalog.number(r,"UnlockTutorialTask")).max().orElse(0);
            var saved=progress.tutorialProgress.stream().filter(t->t.division==id).findFirst().orElse(null);
            if(saved==null){saved=new GridFightProgress.Tutorial();saved.division=id;saved.season=c.season;progress.tutorialProgress.add(saved);changed=true;}
            if(saved.progressId<completion){saved.progressId=completion;changed=true;}
            if(saved.lastAcknowledgedTask<task){saved.lastAcknowledgedTask=task;changed=true;}
            if(!progress.finishedTutorials.contains(id)){progress.finishedTutorials.add(id);changed=true;}
            if(!progress.userPolicyTutorialStageIds.contains(id)){progress.userPolicyTutorialStageIds.add(id);changed=true;}
        }
        if(changed)persist();
    }}

    /** Exact RPC-id replay guard: an intentional second click has a different id and still incurs its normal cost. */
    public void handle(int command,byte[] request,int packetId)throws Exception { synchronized(player) {
        if(connection!=player.getSession()){connection=player.getSession();replies.clear();}
        onTick(engine().nowMillis());
        var active=progress.run;
        emu.lunarcore.LunarCore.getLogger().debug("GridFight request uid={} command={} rpc={} phase={} queue={}",player.getUid(),command,Integer.toUnsignedLong(packetId),active==null?-1:active.phase,active==null?0:active.queue);
        var cached=packetId==0?null:replies.get(packetId);
        if(cached!=null){
            if(cached.command()!=command||!Arrays.equals(cached.request(),request))throw new IllegalArgumentException("Conflicting GridFight RPC id");
            for(var message:cached.emissions())emit(message);
            // Keep the original outcome/replay guard, but never leave a pre-expiry shop visible.
            if(cached.timerRevision()!=timerRevision)emit(new Emission(GridFightGetDataScRsp,GridFightPackets.data(progress,engine()).toByteArray()));
            return;
        }
        pendingReplies.clear();dispatch(command,request,packetId);
        var messages=List.copyOf(pendingReplies);
        if(packetId!=0){replies.put(packetId,new Replay(command,request.clone(),messages,timerRevision));while(replies.size()>64)replies.remove(replies.keySet().iterator().next());}
        for(var message:messages)emit(message);
    
    }}
    private void emit(Emission message){var packet=new emu.lunarcore.server.packet.BasePacket(message.command());packet.setData(message.body());player.sendPacket(packet);}
    private void reply(int opcode,ProtoMessage<?> body){pendingReplies.add(new Emission(opcode,body.toByteArray()));}
    private boolean ensureForecast(GridFightProgress.Run run){
        if(run==null||run.settled)return true;
        boolean added=run.forecastVersion==0;
        boolean previewMissing=engine().node(run)!=null&&("EliteBranch".equals(engine().node(run).type())?(run.encounter==null||run.encounter.node!=run.node):!"Supply".equals(engine().node(run).type())&&run.battlePlanNode!=run.node);
        if(!added&&!previewMissing)return GridFightBattlePlans.prepareForecast(run,engine())&&GridFightBattlePlans.preparePreview(run,engine());
        var before=BOARD_JSON.fromJson(BOARD_JSON.toJson(run),GridFightProgress.Run.class);
        var candidate=BOARD_JSON.fromJson(BOARD_JSON.toJson(run),GridFightProgress.Run.class);
        if(!GridFightBattlePlans.prepareForecast(candidate,engine())||!GridFightBattlePlans.preparePreview(candidate,engine()))return false;
        copyPlan(run,candidate);
        try{persist();}catch(RuntimeException failure){copyPlan(run,before);throw failure;}
        return true;
    }
    /** Only derived plan fields are adopted; callers retain the same owned run reference and economy. */
    private static void copyPlan(GridFightProgress.Run target,GridFightProgress.Run source){
        target.forecastVersion=source.forecastVersion;target.baseEnemyDifficulty=source.baseEnemyDifficulty;target.campIds=source.campIds;target.bossForecasts=source.bossForecasts;
        target.battlePlanNode=source.battlePlanNode;target.battleCampId=source.battleCampId;target.battleWaves=source.battleWaves;target.battleEliteGroup=source.battleEliteGroup;target.encounter=source.encounter;
    }
    private int change(BooleanSupplier action,int finishedQueue){
        return change(action,finishedQueue,0);
    }
    private int change(BooleanSupplier action,int finishedQueue,int source){
        var run=progress.run;var before=GridFightPackets.roleSnapshot(run);
        var oldAugments=run==null?java.util.Set.<Integer>of():java.util.Set.copyOf(run.investments);
        var inventory=GridFightPackets.inventorySnapshot(run);
        if(run==null||!ensureForecast(run))return 1;var backup=BOARD_JSON.fromJson(BOARD_JSON.toJson(run),GridFightProgress.Run.class);
        run.investmentEffects.clear();
        try{if(!action.getAsBoolean()){if(!BOARD_JSON.toJson(run).equals(BOARD_JSON.toJson(backup)))progress.run=backup;return 1;}GridFightDice.reconcile(run,engine().data());GridFightInvestments.drain(run,engine());GridFightSpotLights.reconcile(run);GridFightRoleForges.begin(run,engine());GridFightTrailblaze.reconcile(run,engine());persist();}catch(RuntimeException failure){progress.run=backup;throw failure;}
        var sync=GridFightPackets.sync(run,engine(),before,finishedQueue);
        if(source!=0)for(var result:sync.getMutableResultList())result.setUpdateSourceValue(source);
        if(!run.investmentEffects.isEmpty())sync=GridFightPackets.investmentSync(run,backup,engine(),finishedQueue,true,source);
        else {
            var prelude=GridFightProtocol4752.GridFightSyncUpdateResultScNotify.newInstance();
            GridFightSpotLights.transition(prelude.getMutableResultList().next(),backup,run,engine());
            if(prelude.getResultList().get(0).getUpdateDynamicList().length()>0){for(var result:sync.getResultList())prelude.addResultList(result);sync=prelude;}
            GridFightTrailblaze.transition(sync.getMutableResultList().get(sync.getResultList().length()-1),backup,run,engine());
        }
        var added=run.investments.stream().filter(id->!oldAugments.contains(id)).toList();
        if(!added.isEmpty()){
            var prelude=GridFightProtocol4752.GridFightSyncUpdateResultScNotify.newInstance();
            var result=prelude.getMutableResultList().next();
            for(int id:added)result.getMutableUpdateDynamicList().next().getMutableAddAugmentInfo().getMutableUpdateAugmentInfo().setAugmentId(id).setIsActive(true);
            for(var resultData:sync.getResultList())prelude.addResultList(resultData);sync=prelude;
        }
        int inventorySource=source==14&&inventory.equipment().keySet().stream().anyMatch(id->run.equipment.stream().noneMatch(item->item.id==id))?13:source;
        if(run.investmentEffects.isEmpty()){var prelude=GridFightPackets.inventorySync(run,inventory,inventorySource);for(var result:sync.getResultList())prelude.addResultList(result);sync=prelude;}
        reply(GridFightSyncUpdateResultScNotify,sync);
        if(GridFightInvestments.interestCap(run,engine())!=GridFightInvestments.interestCap(backup,engine())||GridFightInvestments.expCost(run,engine())!=GridFightInvestments.expCost(backup,engine())||GridFightSpotLights.difficulty(run,engine().data())!=GridFightSpotLights.difficulty(backup,engine().data()))reply(GridFightGetDataScRsp,GridFightPackets.data(progress,engine()));
        run.investmentEffects.clear();return 0;
    }
    private int collectOrbs(GridFightProgress.Run run,java.util.List<Integer> ids,boolean all){
        if(run==null||!ensureForecast(run))return 1;
        class Snapshot {GridFightProgress.Run spotlight=GridFightInvestments.copy(run);Map<Integer,byte[]> roles=GridFightPackets.roleSnapshot(run);GridFightPackets.InventorySnapshot inventory=GridFightPackets.inventorySnapshot(run);java.util.Set<Integer> orbs=run.orbs.stream().map(orb->orb.id).collect(java.util.stream.Collectors.toSet());}
        var before=new Snapshot();var messages=new ArrayList<Emission>();
        var candidate=BOARD_JSON.fromJson(BOARD_JSON.toJson(run),GridFightProgress.Run.class);
        var applications=GridFightRewards.open(candidate,engine(),ids,all,(state,application)->{
            var opened=GridFightProtocol4752.GridFightOpenOrbResultScNotify.newInstance().setUniqueId(application.uniqueId());
            for(var reward:application.drops()){var drop=opened.getMutableDropInfo().getMutableDropList().next().setDropTypeValue(reward.type()).setItemId(reward.itemId()).setNum(reward.num());if(reward.type()==4)drop.getMutableParam().setRoleStar(reward.star());}
            messages.add(new Emission(GridFightOpenOrbResultScNotify,opened.toByteArray()));
            var sync=GridFightProtocol4752.GridFightSyncUpdateResultScNotify.newInstance();
            // OrbSummarizer reads effectParamList[0] for EVERY UseOrb result. Group removal and
            // earned deltas together; a separate unparameterized inventory/board result crashes it.
            var result=sync.getMutableResultList().next().setUpdateSourceValue(1).addEffectParamList(application.uniqueId()).addEffectParamList(application.orbId());
            result.getMutableUpdateDynamicList().next().setRemoveOrbUniqueId(application.uniqueId());
            var orbState=state.investmentEffects.isEmpty()?state:state.investmentEffects.getFirst().before();
            for(var orb:orbState.orbs)if(!before.orbs.contains(orb.id))result.getMutableUpdateDynamicList().next().getMutableOrbInfo().setUniqueId(orb.id).setOrbItemId(orb.itemId);
            GridFightSpotLights.reconcile(orbState);GridFightSpotLights.transition(result,before.spotlight,orbState,engine());
            for(var update:GridFightPackets.inventorySync(orbState,before.inventory,0).getResultList())for(var delta:update.getUpdateDynamicList())result.addUpdateDynamicList(delta);
            for(var update:GridFightPackets.sync(orbState,engine(),before.roles,0).getResultList())for(var delta:update.getUpdateDynamicList())result.addUpdateDynamicList(delta);
            messages.add(new Emission(GridFightSyncUpdateResultScNotify,sync.toByteArray()));
            if(!state.investmentEffects.isEmpty()){messages.add(new Emission(GridFightSyncUpdateResultScNotify,GridFightPackets.investmentSync(state,orbState,engine(),0,true).toByteArray()));state.investmentEffects.clear();}
            before.spotlight=GridFightInvestments.copy(state);before.roles=GridFightPackets.roleSnapshot(state);before.inventory=GridFightPackets.inventorySnapshot(state);before.orbs=state.orbs.stream().map(orb->orb.id).collect(java.util.stream.Collectors.toSet());
        });
        if(applications.isEmpty())return 1;
        var beforeTrail=GridFightInvestments.copy(candidate);GridFightTrailblaze.reconcile(candidate,engine());
        var trailSync=GridFightPackets.investmentSync(candidate,beforeTrail,engine(),0,false);
        for(var result:trailSync.getResultList())if(result.getUpdateDynamicList().length()>0){messages.add(new Emission(GridFightSyncUpdateResultScNotify,trailSync.toByteArray()));break;}
        candidate.investmentEffects.clear();
        int previousPhase=candidate.phase;GridFightRoleForges.begin(candidate,engine());
        if(candidate.phase!=previousPhase)messages.add(new Emission(GridFightSyncUpdateResultScNotify,GridFightPackets.sync(candidate,engine(),GridFightPackets.roleSnapshot(candidate),0).toByteArray()));
        progress.run=candidate;try{persist();}catch(RuntimeException failure){progress.run=run;throw failure;}
        pendingReplies.addAll(messages);return 0;
    }
    private int selectPortal(GridFightProgress.Run run,int queue,int portal){
        var before=GridFightPackets.roleSnapshot(run);
        if(!ensureForecast(run)||!engine().portal(run,queue,portal))return 1;
        persist();
        reply(GridFightSyncUpdateResultScNotify,GridFightPackets.portalSelectionSync(run,engine(),before,queue));
        return 0;
    }
    private int selectSupply(GridFightProgress.Run run,int queue,int selectedIndex){
        // Native cards are numbered1..N. Keep Engine.supply's zero-based API internal.
        if(run==null||run.phase!=SUPPLY||run.queue!=queue||selectedIndex<1||selectedIndex>run.choiceOffers.size())return 1;
        var before=GridFightPackets.roleSnapshot(run);
        var oldEquipment=run.equipment.stream().map(item->item.id).collect(java.util.stream.Collectors.toSet());
        if(!ensureForecast(run))return 1;var backup=GridFightInvestments.copy(run);run.investmentEffects.clear();
        try{if(!engine().supply(run,queue,selectedIndex-1)){progress.run=backup;return 1;}GridFightDice.reconcile(run,engine().data());GridFightInvestments.drain(run,engine());GridFightSpotLights.reconcile(run);GridFightRoleForges.begin(run,engine());GridFightTrailblaze.reconcile(run,engine());persist();}catch(RuntimeException failure){progress.run=backup;throw failure;}
        if(run.investmentEffects.isEmpty()){
            var sync=GridFightPackets.supplySelectionSync(run,engine(),before,oldEquipment,queue,selectedIndex);
            GridFightSpotLights.transition(sync.getMutableResultList().get(0),backup,run,engine());GridFightTrailblaze.transition(sync.getMutableResultList().get(0),backup,run,engine());reply(GridFightSyncUpdateResultScNotify,sync);
        }
        else{var selected=run.investmentEffects.getFirst().before();var sync=GridFightPackets.supplySelectionSync(selected,engine(),before,oldEquipment,queue,selectedIndex,false);GridFightSpotLights.transition(sync.getMutableResultList().get(0),backup,selected,engine());GridFightTrailblaze.transition(sync.getMutableResultList().get(0),backup,selected,engine());for(var delta:GridFightPackets.investmentSync(run,selected,engine(),0,true).getResultList())sync.addResultList(delta);reply(GridFightSyncUpdateResultScNotify,sync);}
        run.investmentEffects.clear();
        return 0;
    }
    private int selectEncounter(GridFightProgress.Run run,int queue,int selectedId,boolean update){
        if(!ensureForecast(run)||!engine().selectEncounter(run,queue,selectedId,update))return 1;
        persist();reply(GridFightSyncUpdateResultScNotify,GridFightPackets.encounterSelectionSync(run,engine(),update?0:queue));return 0;
    }
    private void dispatch(int command,byte[] bytes,int packetId)throws Exception {
        var e=engine();var r=progress.run;
        switch(command){
            case GridFightGetDataCsReq -> {
                GridFightProtocol4752.GridFightGetDataCsReq.parseFrom(bytes);applyUserRequestedTutorialSkip();
                reply(GridFightGetDataScRsp,ensureForecast(r)?GridFightPackets.data(progress,e):GridFightProtocol4752.GridFightGetDataScRsp.newInstance().setRetcode(1));
            }
            case GridFightStartGamePlayCsReq -> {
                var req=GridFightProtocol4752.GridFightStartGamePlayCsReq.parseFrom(bytes);var rsp=GridFightProtocol4752.GridFightStartGamePlayScRsp.newInstance();
                applyUserRequestedTutorialSkip();
                // Tutorial request routing is resolved only by the primary season/tutorial table, not arbitrary client division ids.
                int division=req.getDivisionId();
                if(division==0&&req.getMPJPLKKJNGE()>0&&e.data().tutorial(req.getMPJPLKKJNGE()))division=req.getMPJPLKKJNGE();
                boolean tutorial=req.getMPJPLKKJNGE()>0||e.data().tutorial(division);
                if(tutorial)unsupported(command,"tutorial task scheduler has no verified source");
                var run=tutorial||!e.data().canStart(progress,division)||player.getBattle()!=null||player.getInstance()!=null||r!=null&&!r.settled?null:e.start(progress.nextRunId,req.getSeason(),division,req.getIsOverlock(),req.getMPJPLKKJNGE(),new java.security.SecureRandom().nextLong());
                if(run==null)rsp.setRetcode(1);
                else{
                    int previousId=progress.nextRunId,previousSeason=progress.season;progress.nextRunId=Math.addExact(progress.nextRunId,1);progress.run=run;progress.season=run.season;
                    try{persist();}catch(RuntimeException failure){progress.run=r;progress.nextRunId=previousId;progress.season=previousSeason;throw failure;}
                    rsp.setCurrentInfo(GridFightPackets.current(run,e,progress.appliedReferenceSecond));
                }
                String reason=run!=null?"accepted":tutorial?"tutorial_unsupported":!e.data().canStart(progress,division)?"division_unavailable":player.getBattle()!=null?"battle_active":player.getInstance()!=null?"instance_active":r!=null&&!r.settled?"run_unsettled":"invalid_parameters";
                emu.lunarcore.LunarCore.getLogger().debug("GridFight start uid={} rpc={} season={} division={} tutorial={} currentInstance={} battle={} existingUnsettled={} response={} retcode={} reason={}",player.getUid(),Integer.toUnsignedLong(packetId),req.getSeason(),division,tutorial,player.getInstance()!=null,player.getBattle()!=null,r!=null&&!r.settled,GridFightStartGamePlayScRsp,rsp.getRetcode(),reason);
                reply(GridFightStartGamePlayScRsp,rsp);
            }
            case GridFightResumeGamePlayCsReq -> {
                var req=GridFightProtocol4752.GridFightResumeGamePlayCsReq.parseFrom(bytes);int result=r!=null&&!r.settled&&r.id==req.getUniqueId()&&ensureForecast(r)?0:1;
                String reason=result==0?"accepted":r==null?"missing_run":r.settled?"settled":r.id!=req.getUniqueId()?"id_mismatch":"forecast_reference_invalid";
                emu.lunarcore.LunarCore.getLogger().debug("GridFight resume uid={} rpc={} requestedID={} savedID={} settled={} response={} retcode={} reason={}",player.getUid(),Integer.toUnsignedLong(packetId),req.getUniqueId(),r==null?0:r.id,r!=null&&r.settled,GridFightResumeGamePlayScRsp,result,reason);
                reply(GridFightResumeGamePlayScRsp,GridFightProtocol4752.GridFightResumeGamePlayScRsp.newInstance().setRetcode(result));
            }
            case NLMAAHDFLGC -> {
                GridFightProtocol4752.NLMAAHDFLGC.parseFrom(bytes);
                reply(GridFightSpotLightEnterScRsp,GridFightProtocol4752.GridFightSpotLightEnterScRsp.newInstance().setRetcode(change(()->GridFightSpotLights.enter(r,e),0)));
            }
            case LLIKPBNDNAG -> {
                var req=GridFightProtocol4752.LLIKPBNDNAG.parseFrom(bytes);
                reply(GridFightSpotLightReplaceScRsp,GridFightProtocol4752.GridFightSpotLightReplaceScRsp.newInstance().setRetcode(change(()->GridFightSpotLights.replace(r,e,req.getUniqueId()),0)));
            }
            case GridFightHandlePendingActionCsReq -> {
                var req=GridFightProtocol4752.GridFightHandlePendingActionCsReq.parseFrom(bytes);int queue=req.getQueuePosition();
                // Unidentified/new oneof arms explicitly fail rather than acknowledging an unapplied choice.
                int result=1;
                if(req.hasPortalSelectAction())result=selectPortal(r,queue,req.getPortalSelectAction().getPortalId());
                else if(req.hasPortalRerollAction())result=change(()->e.rerollPortal(r,queue),0);
                else if(req.hasRoundBeginAction())result=change(()->e.round(r,queue),queue);
                else if(req.hasReturnPreparationAction())result=change(()->e.returnPreparation(r,queue),queue);
                else if(req.hasDKDFDGJGIHM())result=change(()->GridFightSpotLights.select(r,e,queue,req.getDKDFDGJGIHM().getIHHNLLAJAGB(),req.getDKDFDGJGIHM().getRoleId()),queue);
                else if(req.hasPBEJCFAJLGE())result=change(()->GridFightSpotLights.reroll(r,e,queue,req.getPBEJCFAJLGE().getIHHNLLAJAGB()),0);
                else if(req.hasMHBGJCOIMPA())result=change(()->GridFightSpotLights.cancel(r,queue),queue);
                else if(req.hasInvestmentSelectAction())result=change(()->e.investment(r,queue,req.getInvestmentSelectAction().getAugmentId()),queue);
                else if(req.hasHHNHGJMOGDD())result=change(()->GridFightRoleForges.select(r,e,queue,req.getHHNHGJMOGDD().getPFIKCNFBGHE()),queue);
                else if(req.hasInvestmentRerollAction())result=change(()->e.rerollInvestment(r,queue,req.getInvestmentRerollAction().getAugmentId()),0);
                else if(req.hasSupplySelectAction()){
                    var picks=req.getSupplySelectAction().getSelectSupplyIndexes();if(picks.length()==1)result=selectSupply(r,queue,picks.get(0));
                }
                else if(req.hasEliteBranchRerollAction())result=change(()->e.rerollEncounter(r,queue),0);
                else if(req.hasEliteBranchSelectAction())result=selectEncounter(r,queue,req.getEliteBranchSelectAction().getEliteBranchId(),false);
                else if(req.hasRecommendEquipmentSelectAction()){
                    var inventory=GridFightPackets.inventorySnapshot(r);
                    if(r!=null){var backup=BOARD_JSON.fromJson(BOARD_JSON.toJson(r),GridFightProgress.Run.class);try{if(GridFightEquipment.selectRecommended(r,e.data(),queue,req.getRecommendEquipmentSelectAction().getEquipmentId())){persist();var notify=GridFightPackets.inventorySync(r,inventory,26);var finish=notify.getMutableResultList().next();finish.getMutableUpdateDynamicList().next().setFinishPendingActionPos(queue);finish.getMutableUpdateDynamicList().next().getMutableLockInfo();var resumed=notify.getMutableResultList().next();if(e.pending(r)){resumed.getMutableUpdateDynamicList().next().setLockInfo(GridFightPackets.lock(r,e));resumed.getMutableUpdateDynamicList().next().setPendingAction(GridFightPackets.pending(r,e));}reply(GridFightSyncUpdateResultScNotify,notify);result=0;}}catch(RuntimeException failure){progress.run=backup;throw failure;}}
                }
                emu.lunarcore.LunarCore.getLogger().debug("GridFight pending uid={} rpc={} requestedQueue={} phase={} queue={} response={} retcode={}",player.getUid(),Integer.toUnsignedLong(packetId),queue,r==null?-1:r.phase,r==null?0:r.queue,GridFightHandlePendingActionScRsp,result);
                reply(GridFightHandlePendingActionScRsp,GridFightProtocol4752.GridFightHandlePendingActionScRsp.newInstance().setRetcode(result).setQueuePosition(queue));
            }
            case GridFightBuyGoodsCsReq -> {
                var req=GridFightProtocol4752.GridFightBuyGoodsCsReq.parseFrom(bytes);var slots=new ArrayList<Integer>();for(int index:req.getGoodsIndexList())slots.add(index);
                if(req.getBuyAll()&&r!=null){int budget=r.gold;slots.clear();for(int i=0;i<r.shop.size();i++){var g=r.shop.get(i);if(!g.sold&&g.price<=budget){slots.add(i);budget-=g.price;}}}
                int result=change(()->e.buy(r,slots),0);var rsp=GridFightProtocol4752.GridFightBuyGoodsScRsp.newInstance().setRetcode(result);if(result==0)for(int slot:slots)rsp.addGoodsIndexList(slot);reply(GridFightBuyGoodsScRsp,rsp);
            }
            case GridFightRefreshShopCsReq -> {GridFightProtocol4752.GridFightRefreshShopCsReq.parseFrom(bytes);reply(GridFightRefreshShopScRsp,GridFightProtocol4752.GridFightRefreshShopScRsp.newInstance().setRetcode(change(()->e.refreshShop(r),0)));}
            case GridFightLockShopCsReq -> {var req=GridFightProtocol4752.GridFightLockShopCsReq.parseFrom(bytes);reply(GridFightLockShopScRsp,GridFightProtocol4752.GridFightLockShopScRsp.newInstance().setRetcode(change(()->e.lockShop(r,req.getIsLock()),0)));}
            case GridFightBuyExpCsReq -> {GridFightProtocol4752.GridFightBuyExpCsReq.parseFrom(bytes);int result=change(()->e.buyExp(r),0);emu.lunarcore.LunarCore.getLogger().debug("GridFight buyexp uid={} retcode={} level={} exp={} required={} gold={} cost={} reason={}",player.getUid(),result,r==null?0:r.level,r==null?0:r.exp,r==null?0:GridFightCatalog.number(e.data().levels.get(r.level),"LevelUpExp"),r==null?0:r.gold,e.data().constant("GridFight_LevelUpGold"),result==0?"accepted":r==null?"no_run":r.settled?"settled":r.phase!=PREPARING?"phase":r.level>=e.data().maxLevel()?"level_cap":r.gold<e.data().constant("GridFight_LevelUpGold")?"insufficient_gold":"invalid_state");reply(GridFightBuyExpScRsp,GridFightProtocol4752.GridFightBuyExpScRsp.newInstance().setRetcode(result));}
            case GridFightRecycleRoleCsReq -> {var req=GridFightProtocol4752.GridFightRecycleRoleCsReq.parseFrom(bytes);reply(GridFightRecycleRoleScRsp,GridFightProtocol4752.GridFightRecycleRoleScRsp.newInstance().setRetcode(change(()->e.sell(r,req.getUniqueId()),0)));}
            case GridFightUpdatePosCsReq -> {
                var req=GridFightProtocol4752.GridFightUpdatePosCsReq.parseFrom(bytes);var positions=new LinkedHashMap<Integer,Integer>();boolean duplicate=false;
                for(var pos:req.getPosInfoList())if(positions.put(pos.getUniqueId(),pos.getPos())!=null)duplicate=true;
                int result=duplicate?1:change(()->e.positions(r,positions),0);reply(GridFightUpdatePosScRsp,GridFightProtocol4752.GridFightUpdatePosScRsp.newInstance().setRetcode(result));
            }
            case GridFightBackToPrepareCsReq -> {GridFightProtocol4752.GridFightBackToPrepareCsReq.parseFrom(bytes);reply(LFDIMJCMNDJ,GridFightProtocol4752.LFDIMJCMNDJ.newInstance().setPLDKENJLKME(r!=null&&r.phase==PREPARING?0:1));}
            case GridFightGetFormationCsReq -> {GridFightProtocol4752.GridFightGetFormationCsReq.parseFrom(bytes);reply(GetGameFormationScRsp,GridFightProtocol4752.GetGameFormationScRsp.newInstance());}
            case GridFightQuitLeaveGamePlayCsReq -> {GridFightProtocol4752.GridFightQuitLeaveGamePlayCsReq.parseFrom(bytes);reply(GridFightQuitLeaveGamePlayScRsp,GridFightProtocol4752.GridFightQuitLeaveGamePlayScRsp.newInstance().setRetcode(player.getBattle()==null?0:1));}
            case GridFightQuitSettleCsReq -> {
                GridFightProtocol4752.GridFightQuitSettleCsReq.parseFrom(bytes);int result=1;
                if(player.getBattle()==null&&r!=null){if(!r.settled){
                    var candidate=BOARD_JSON.fromJson(BOARD_JSON.toJson(r),GridFightProgress.Run.class);candidate.settled=true;candidate.phase=FINISHED;progress.run=candidate;
                    try{persist();}catch(RuntimeException failure){progress.run=r;throw failure;}
                    reply(GridFightSettleNotify,settle(candidate,1));
                }result=0;}
                reply(GridFightQuitSettleScRsp,GridFightProtocol4752.GridFightQuitSettleScRsp.newInstance().setRetcode(result));
            }
            case GridFightEnterBattleStageCsReq -> {GridFightProtocol4752.GridFightEnterBattleStageCsReq.parseFrom(bytes);enterBattle();}
            case GridFightDestroyWeeklyRewardCsReq -> {
                var req=GridFightProtocol4752.GridFightDestroyWeeklyRewardCsReq.parseFrom(bytes);
                var rsp=GridFightProtocol4752.GridFightDestroyWeeklyRewardScRsp.newInstance();
                boolean changed=false;
                for(int rank:req.getGDCFLPLFJCI()){
                    if(e.data().scoreRewards.containsKey(rank)&&!progress.claimedWeeklyRewards.contains(rank)){progress.claimedWeeklyRewards.add(rank);changed=true;}
                }
                if(changed)persist();
                rsp.setMGBNEAHCDMA(weeklyScoreInfo(e.data()));
                reply(GridFightDestroyWeeklyRewardScRsp,rsp);
            }
            case GridFightEquipCraftCsReq -> {var req=GridFightProtocol4752.GridFightEquipCraftCsReq.parseFrom(bytes);var materials=new ArrayList<Integer>();for(int id:req.getMaterialUniqueIdList())materials.add(id);int result=change(()->GridFightEquipment.craft(r,e.data(),req.getTargetEquipmentId(),materials,req.getSourceValue(),req.getTrackId()),0,13);reply(GridFightEquipCraftScRsp,GridFightProtocol4752.GridFightEquipCraftScRsp.newInstance().setRetcode(result));}
            case GridFightEquipDressCsReq -> {var req=GridFightProtocol4752.GridFightEquipDressCsReq.parseFrom(bytes);int result=change(()->GridFightEquipment.dress(r,e.data(),req.getRoleUniqueId(),req.getEquipmentUniqueId()),0,14);reply(GridFightEquipDressScRsp,GridFightProtocol4752.GridFightEquipDressScRsp.newInstance().setRetcode(result));}
            case GridFightFinishTutorialCsReq -> {
                var req=GridFightProtocol4752.GridFightFinishTutorialCsReq.parseFrom(bytes);
                int taskOrDiv=req.getEGAPEGCKDFJ();
                if(taskOrDiv>0&&!progress.finishedTutorials.contains(taskOrDiv))progress.finishedTutorials.add(taskOrDiv);
                for(var saved:progress.tutorialProgress)if(saved.lastAcknowledgedTask<taskOrDiv)saved.lastAcknowledgedTask=taskOrDiv;
                persist();
                reply(GridFightFinishTutorialScRsp,GridFightProtocol4752.GridFightFinishTutorialScRsp.newInstance().setRetcode(0));
            }
            case GridFightGetArchiveCsReq -> {
                var req=GridFightProtocol4752.GridFightGetArchiveCsReq.parseFrom(bytes);
                var rsp=GridFightProtocol4752.GridFightGetArchiveScRsp.newInstance().setTypeValue(req.getTypeValue());
                if(r!=null&&r.settled){
                    var arch=rsp.getMutableMCGGPONOCKC().next().setOBNEAIPKGKL(System.currentTimeMillis()/1000).setLJNGPCKPJLF(r.id).setGEGMHOMNBDG(r.season).setBAAGDILLLME(r.divisionId).setPMBNKEFCICH(r.battlesFinished).setIECKKCHJMLP(r.hp>0);
                    arch.setBFLLJJBHLDF(settle(r,r.hp>0?3:2).getFinishInfo());
                }
                reply(GridFightGetArchiveScRsp,rsp);
            }
            case GridFightGetOrbCsReq -> {var req=GridFightProtocol4752.GridFightGetOrbCsReq.parseFrom(bytes);var ids=new ArrayList<Integer>();for(int id:req.getOrbUniqueIdList())ids.add(id);int result=collectOrbs(r,ids,req.getTakeAll());emu.lunarcore.LunarCore.getLogger().debug("GridFight collect uid={} requested={} all={} retcode={} remaining={}",player.getUid(),ids.size(),req.getTakeAll(),result,progress.run==null?0:progress.run.orbs.size());reply(GridFightGetOrbScRsp,GridFightProtocol4752.GridFightGetOrbScRsp.newInstance().setRetcode(result));}
            case GridFightPermanentTalentEnableCsReq -> {
                var req=GridFightProtocol4752.GridFightPermanentTalentEnableCsReq.parseFrom(bytes);
                int tid=req.getFGCLPKIDGFK();var cfg=e.data().permanentTalents.get(tid);
                var rsp=GridFightProtocol4752.GridFightPermanentTalentEnableScRsp.newInstance();
                if(cfg==null||progress.permanentTalents.contains(tid)||!GridFightCatalog.ints(cfg,"PreTalentIDList").stream().allMatch(progress.permanentTalents::contains)){rsp.setRetcode(1);}
                else{progress.permanentTalents.add(tid);persist();rsp.setCKHCLKOALKE(tid);}
                reply(GridFightPermanentTalentEnableScRsp,rsp);
            }
            case GridFightPermanentTalentResetCsReq -> {
                GridFightProtocol4752.GridFightPermanentTalentResetCsReq.parseFrom(bytes);
                if(!progress.permanentTalents.isEmpty()){progress.permanentTalents.clear();persist();}
                reply(GridFightPermanentTalentResetScRsp,GridFightProtocol4752.GridFightPermanentTalentResetScRsp.newInstance().setRetcode(0));
            }
            case GridFightRecycleItemCsReq -> {
                var req=GridFightProtocol4752.GridFightRecycleItemCsReq.parseFrom(bytes);
                int result=change(()->GridFightEquipment.recycle(r,e,req.getPEBCBLBLMPH()),0);
                reply(GridFightRecycleItemScRsp,GridFightProtocol4752.GridFightRecycleItemScRsp.newInstance().setRetcode(result));
            }
            case GridFightSeasonTalentEnableCsReq -> {
                var req=GridFightProtocol4752.GridFightSeasonTalentEnableCsReq.parseFrom(bytes);
                int tid=req.getFGCLPKIDGFK();var cfg=e.data().seasonTalents.get(tid);
                var rsp=GridFightProtocol4752.GridFightSeasonTalentEnableScRsp.newInstance();
                if(cfg==null||progress.seasonTalents.contains(tid)||!GridFightCatalog.ints(cfg,"PreTalentIDList").stream().allMatch(progress.seasonTalents::contains)){rsp.setRetcode(1);}
                else{progress.seasonTalents.add(tid);persist();rsp.setCKHCLKOALKE(tid);}
                reply(GridFightSeasonTalentEnableScRsp,rsp);
            }
            case GridFightSeasonTalentResetCsReq -> {
                GridFightProtocol4752.GridFightSeasonTalentResetCsReq.parseFrom(bytes);
                if(!progress.seasonTalents.isEmpty()){progress.seasonTalents.clear();persist();}
                reply(GridFightSeasonTalentResetScRsp,GridFightProtocol4752.GridFightSeasonTalentResetScRsp.newInstance().setRetcode(0));
            }
            case GridFightSummonProjectionCsReq -> {
                var req=GridFightProtocol4752.GridFightSummonProjectionCsReq.parseFrom(bytes);
                int pid=req.getLKMEMKLGIIK();
                int result=1;
                if(r!=null&&!r.settled&&e.data().projections.containsKey(pid)&&!r.summonedProjections.contains(pid)){
                    r.summonedProjections.add(pid);persist();result=0;
                }
                reply(GridFightSummonProjectionScRsp,GridFightProtocol4752.GridFightSummonProjectionScRsp.newInstance().setRetcode(result));
            }
            case GridFightTakeWeeklyRewardCsReq -> {
                var req=GridFightProtocol4752.GridFightTakeWeeklyRewardCsReq.parseFrom(bytes);
                var rsp=GridFightProtocol4752.GridFightTakeWeeklyRewardScRsp.newInstance();
                var itemMap=new emu.lunarcore.game.inventory.ItemParamMap();
                var claimedNow=new ArrayList<Integer>();
                for(int rank:req.getJKCEBHFIENI()){
                    var row=e.data().scoreRewards.get(rank);
                    if(row==null||progress.claimedWeeklyRewards.contains(rank)||progress.weeklyScore<GridFightCatalog.number(row,"Score"))continue;
                    int rewardId=GridFightCatalog.number(row,"Reward");
                    var reward=emu.lunarcore.data.GameData.getRewardExcelMap().get(rewardId);
                    if(reward!=null&&reward.getRewards()!=null)for(var entry:reward.getRewards().int2IntEntrySet())if(entry.getIntValue()>0)itemMap.put(entry.getIntKey(),Math.addExact(itemMap.get(entry.getIntKey()),entry.getIntValue()));
                    progress.claimedWeeklyRewards.add(rank);claimedNow.add(rank);
                }
                if(!claimedNow.isEmpty()){
                    var added=player.getInventory().addItems(itemMap);persist();
                    for(var item:added)rsp.getMutableENGHMIAMPLG().addItemList(GridFightProtocol4752.Item.parseFrom(item.toProto().toByteArray()));
                    for(int rank:claimedNow)rsp.addNGKOFMBBGNL(rank);
                }
                rsp.setMGBNEAHCDMA(weeklyScoreInfo(e.data()));
                reply(GridFightTakeWeeklyRewardScRsp,rsp);
            }
            case GridFightTrackTraitCsReq -> {
                var req=GridFightProtocol4752.GridFightTrackTraitCsReq.parseFrom(bytes);
                int tid=req.getCOPNJMBGNDO();boolean track=req.getBJDOINAHDLN();
                int result=0;
                if(track){
                    if(!e.data().traits.containsKey(tid)||progress.trackedTraits.size()>=e.data().constant("GridFight_MaxTraitTrackNum")&&!progress.trackedTraits.contains(tid))result=1;
                    else if(!progress.trackedTraits.contains(tid)){progress.trackedTraits.add(tid);persist();}
                }else{if(progress.trackedTraits.remove(Integer.valueOf(tid)))persist();}
                reply(GridFightTrackTraitScRsp,GridFightProtocol4752.GridFightTrackTraitScRsp.newInstance().setRetcode(result));
            }
            case GridFightTraitUpdateCsReq -> {var req=GridFightProtocol4752.GridFightTraitUpdateCsReq.parseFrom(bytes);int result=1;if(req.getTraitId()==GridFightTrailblaze.TRAIT&&req.getEffectId()==GridFightTrailblaze.EFFECT&&req.hasKDBKIPPHMFI())result=change(()->GridFightTrailblaze.buy(r,e,req.getKDBKIPPHMFI().getPos()),0);reply(GridFightTraitUpdateScRsp,GridFightProtocol4752.GridFightTraitUpdateScRsp.newInstance().setRetcode(result));}
            case GridFightUpdateEliteBranchSelectCsReq -> {var req=GridFightProtocol4752.GridFightUpdateEliteBranchSelectCsReq.parseFrom(bytes);int result=r==null?1:selectEncounter(r,r.queue,req.getEliteBranchId(),true);reply(GridFightUpdateEliteBranchSelectScRsp,GridFightProtocol4752.GridFightUpdateEliteBranchSelectScRsp.newInstance().setRetcode(result));}
            case GridFightUpdateEquipTrackCsReq -> {
                var req=GridFightProtocol4752.GridFightUpdateEquipTrackCsReq.parseFrom(bytes);
                boolean changed=false;
                for(var entry:req.getDKEIDONNDCJ()){
                    int id=entry.getBGFFICLCKHE();
                    if(entry.getBJDOINAHDLN()){if(!progress.trackedEquips.contains(id)){progress.trackedEquips.add(id);changed=true;}}
                    else{if(progress.trackedEquips.remove(Integer.valueOf(id)))changed=true;}
                }
                if(changed)persist();
                reply(GridFightUpdateEquipTrackScRsp,GridFightProtocol4752.GridFightUpdateEquipTrackScRsp.newInstance().setRetcode(0));
            }
            case GridFightUpdateEquipTrackPriorityCsReq -> {
                var req=GridFightProtocol4752.GridFightUpdateEquipTrackPriorityCsReq.parseFrom(bytes);
                var ordered=new ArrayList<GridFightProtocol4752.EPELDFBCCEK>();
                for(var entry:req.getBFCMLCJMLOL())ordered.add(entry);
                ordered.sort(java.util.Comparator.comparingInt(GridFightProtocol4752.EPELDFBCCEK::getPriority));
                var next=new ArrayList<Integer>();
                for(var entry:ordered)if(!next.contains(entry.getBGFFICLCKHE()))next.add(entry.getBGFFICLCKHE());
                progress.trackedEquips=next;persist();
                reply(GridFightUpdateEquipTrackPriorityScRsp,GridFightProtocol4752.GridFightUpdateEquipTrackPriorityScRsp.newInstance().setRetcode(0));
            }
            case GridFightUpdateGameRefCsReq -> {
                var req=GridFightProtocol4752.GridFightUpdateGameRefCsReq.parseFrom(bytes);String first=req.getEGCPAOEAGLF(),second=req.getPEOODHOAJMP();var rsp=GridFightProtocol4752.GridFightUpdateGameRefScRsp.newInstance();
                if(first.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>4096||second.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>4096)rsp.setRetcode(1);
                else{if(!first.equals(progress.appliedReferenceFirst)||!second.equals(progress.appliedReferenceSecond)){String oldFirst=progress.appliedReferenceFirst,oldSecond=progress.appliedReferenceSecond;progress.appliedReferenceFirst=first;progress.appliedReferenceSecond=second;try{persist();}catch(RuntimeException failure){progress.appliedReferenceFirst=oldFirst;progress.appliedReferenceSecond=oldSecond;throw failure;}}rsp.setEGCPAOEAGLF(first).setPEOODHOAJMP(second);}
                reply(GridFightUpdateGameRefScRsp,rsp);
            }
            case GridFightUseConsumableCsReq -> {var req=GridFightProtocol4752.GridFightUseConsumableCsReq.parseFrom(bytes);var target=req.getTarget();int role=target.hasRemoveTarget()?target.getRemoveTarget().getRoleUniqueId():target.hasRollTarget()?target.getRollTarget().getRoleUniqueId():target.hasCopyTarget()?target.getCopyTarget().getRoleUniqueId():target.hasRecommendTarget()?target.getRecommendTarget().getRoleUniqueId():0;int item=target.hasUpgradeTarget()?target.getUpgradeTarget().getEquipmentUniqueId():target.hasRollTarget()?target.getRollTarget().getEquipmentUniqueId():0;int result=change(()->GridFightEquipment.useConsumable(r,e,req.getGroupId(),role,item),0,26);reply(GridFightUseConsumableScRsp,GridFightProtocol4752.GridFightUseConsumableScRsp.newInstance().setRetcode(result));}
            case GridFightUseForgeCsReq -> {var req=GridFightProtocol4752.GridFightUseForgeCsReq.parseFrom(bytes);int result=change(()->GridFightEquipment.useForge(r,e.data(),req.getUniqueId(),req.getForgeTargetIndex()),0,16);reply(GridFightUseForgeScRsp,GridFightProtocol4752.GridFightUseForgeScRsp.newInstance().setRetcode(result));}
            case GridFightUseHackOptionCsReq -> {
                var req=GridFightProtocol4752.GridFightUseHackOptionCsReq.parseFrom(bytes);
                int opt=req.getOptionId();
                int result=1;
                if(r!=null&&!r.settled&&opt>0&&!r.usedHackOptions.contains(opt)){
                    r.usedHackOptions.add(opt);r.gold=Math.addExact(r.gold,2);persist();result=0;
                }
                reply(GridFightUseHackOptionScRsp,GridFightProtocol4752.GridFightUseHackOptionScRsp.newInstance().setRetcode(result));
            }
            default -> throw new IllegalArgumentException("Unsupported GridFight operation "+command);
        }
    }

    private void unsupported(int command,String reason){emu.lunarcore.LunarCore.getLogger().warn("GridFight unsupported uid={} command={} reason={} (saved board retained)",player.getUid(),command,reason);}

    private GridFightProtocol4752.NDLNIKCCALK weeklyScoreInfo(GridFightCatalog c){
        long now=System.currentTimeMillis()/1000;
        var info=GridFightProtocol4752.NDLNIKCCALK.newInstance().setStartTime(now-86400L).setEndTime(now+14L*86400L).setEDHKHJAPMKA(progress.weeklyScore);
        for(int rank:progress.claimedWeeklyRewards)info.addOPLNKCOLCKJ(rank);
        return info;
    }

    private void enterBattle()throws Exception {
        var r=progress.run;var response=GridFightProtocol4752.GridFightEnterBattleStageScRsp.newInstance().setRetcode(1);
        if(r!=null&&engine().canBattle(r)&&player.getBattle()==null&&player.getInstance()==null){
            // Resolve plans/trial data on a detached board. A missing source must not reroll the saved run on failure.
            var json=new com.google.gson.Gson();var candidate=json.fromJson(json.toJson(r),GridFightProgress.Run.class);
            var built=GridFightBattlePlans.build(candidate,engine())?GridFightBattleInstance.create(player,this,candidate,engine()):null;
            if(built!=null){
                GridFightRewardRoute.entered(candidate,engine());
                GridFightInvestmentBattle.entered(candidate);candidate.phase=IN_BATTLE;candidate.battleId=built.battle().getId();progress.run=candidate;
                try{persist();}catch(RuntimeException failure){progress.run=r;throw failure;}
                player.setInstance(built.instance());player.setBattle(built.battle());
                var sync=GridFightPackets.sync(candidate,engine(),GridFightPackets.roleSnapshot(candidate),0);
                GridFightRewardRoute.transition(sync.getMutableResultList().get(0),r,candidate,engine());
                reply(GridFightSyncUpdateResultScNotify,sync);
                response.setRetcode(0).setBattleInfo(built.payload());
            }
        }
        reply(GridFightEnterBattleStageScRsp,response);
    }

    GridFightSettleNotify settle(GridFightProgress.Run r,int reason){
        // Native tag1 gates this settlement's earned-XP animation; tag6's misleading name is actually SeasonLevel.
        var notify=GridFightProtocol4752.GridFightSettleNotify.newInstance().setKEJGCDOGEDD(r.settlementExp).setCGKNDIJMOCJ(r.settlementExp).setSeasonExp(GridFightOffering.level(progress.seasonExp,engine().data()).level()).setDivisionId(engine().data().availableDivision(progress)).setHighestDivisionId(engine().data().availableDivision(progress));
        var finish=notify.getMutableFinishInfo().setReasonValue(reason).setIsOverlock(r.overlock);
        finish.getMutableContextData();finish.getMutableAvatarInfo();finish.getMutableBossInfo();
        for(int id:engine().data().initialEquipmentIds)finish.getMutableContextData().addInitialEquipmentIdList(id);
        for(int id:r.roles.stream().map(role->role.roleId).distinct().sorted().toList())finish.getMutableAvatarInfo().addGridFightAvatarList(id);
        for(var boss:r.bossForecasts)finish.getMutableBossInfo().getMutableMonsterList().next().setMonsterId(boss.monsterId).setRoleStar(boss.star);
        if(r.petPalId!=0&&engine().data().petPals.containsKey(r.petPalId)&&engine().data().petPalEffects.containsKey(r.petPalEffectId)&&GridFightCatalog.ints(engine().data().petPals.get(r.petPalId),"EffIDList").contains(r.petPalEffectId))finish.getMutableBBEEGMDAMIB().next().setNDAHDHKGNBG(r.petPalId).setOKGGFNJJLNG(r.petPalEffectId).setMOCLKEPPIGA(true);
        var ranks=engine().data().settleRanks.values().stream().sorted(java.util.Comparator.comparingInt(row->GridFightCatalog.number(row,"ID"))).toList();var rank=reason==3?ranks.stream().filter(row->r.hp>=GridFightCatalog.number(row,"Rank_LeftInterval")&&r.hp<=GridFightCatalog.number(row,"Rank_RightInterval")).findFirst().orElse(null):ranks.getFirst();if(rank!=null)finish.setSettleRank(GridFightCatalog.number(rank,"ID")-1);
        var n=engine().node(r);finish.getMutableBasic().setRouteId(r.routeId).setDivisionId(r.divisionId).setChapterId(n==null?0:n.chapter()).setSectionId(n==null?0:n.section()).setLineupHp(r.hp).setMaxLineupHp(r.maxHp).setBattlesFinished(r.battlesFinished);
        for(var role:r.roles)finish.addGridGameRoleList(GridFightPackets.role(r,role));for(var item:r.equipment)finish.addGridFightEquipmentList(GridFightPackets.equipment(r,item));
        for(var npc:GridFightNpcs.all(r))finish.addGridGameNpcList(GridFightCameo.npc(npc,true));
        for(var trait:GridFightPackets.traits(r,engine().data()).getGridFightTraitInfo())finish.addGridFightTraitInfo(trait);for(int id:r.investments)finish.getMutableSyncAugmentInfo().next().setAugmentId(id).setIsActive(true);if(r.portal!=0)finish.getMutablePortalBuffInfoList().next().setPortalBuffId(r.portal);
        var damage=GridFightPackets.savedDamage(r);for(var row:damage.getRoleStatistics())finish.addRoleStatistics(row);for(var row:damage.getTraitStatistics())finish.addTraitStatistics(row);for(var row:damage.getAugmentStatistics())finish.addAugmentStatistics(row);return notify;
    }

    void finishBattle(GridFightProgress.Run run,emu.lunarcore.game.battle.Battle battle,
            emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus status,
            emu.lunarcore.proto.BattleStatisticsOuterClass.BattleStatistics statistics){ synchronized(player) {
        if(progress.run!=run||run.phase!=IN_BATTLE||run.battleId!=battle.getId())return;
        var previousRun=run;
        run=BOARD_JSON.fromJson(BOARD_JSON.toJson(run),GridFightProgress.Run.class);
        if(!statistics.hasGridFightStatistics()||statistics.getGridFightStatistics().getProgressPercent()>100){
            // Unknown interrupted result cannot become earned progress. Preserve the board for replay.
            run.phase=PREPARING;run.battleId=0;progress.run=run;
            try{persist();}catch(RuntimeException failure){progress.run=previousRun;throw failure;}
            player.setInstance(null);
            GridFightPackets.send(player,GridFightSyncUpdateResultScNotify,GridFightPackets.sync(run,engine(),GridFightPackets.roleSnapshot(run),0));return;
        }
        var nativeStats=statistics.getGridFightStatistics();var node=engine().node(run);var before=GridFightPackets.roleSnapshot(run);
        var damage=GridFightPackets.damage(run,engine().data(),nativeStats);
        int penaltyId=GridFightEncounters.penalty(run,engine());var encounter=GridFightEncounters.selected(run);
        if("EliteBranch".equals(node.type())&&(!GridFightEncounters.valid(run,engine())||encounter==null||run.encounter.rewardGranted||!GridFightEncounters.canGrant(run,engine(),encounter)))throw new IllegalStateException("Invalid saved encounter battle reward");
        var oldEquipment=run.equipment.stream().map(item->item.id).collect(java.util.stream.Collectors.toSet());
        var addedOrbs=new ArrayList<GridFightProgress.Orb>();
        var validatedKills=GridFightLootOrbs.validatedKills(run,nativeStats);
        for(var planned:validatedKills){
            for(int id:planned.orbIds){var orb=new GridFightProgress.Orb();orb.id=run.nextRoleId++;orb.itemId=id;run.orbs.add(orb);addedOrbs.add(orb);}
        }
        GridFightInvestmentBattle.rewards(run,engine(),nativeStats);
        boolean won=status==emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus.BATTLE_END_WIN;
        boolean completed=won||status==emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus.BATTLE_END_LOSE;
        if(completed)GridFightInvestmentBattle.flagRewards(run,engine(),nativeStats);
        if(completed)GridFightLootOrbs.award(run,engine(),validatedKills.size());
        boolean noAvatarDied=true;
        for(var av:statistics.getBattleAvatarList())if(av.hasAvatarStatus()&&av.getAvatarStatus().getLeftHp()<=0.0){noAvatarDied=false;break;}
        var result=engine().finish(run,nativeStats.getProgressPercent(),won,completed?nativeStats:null,noAvatarDied);
        if(completed)GridFightDice.refill(run,engine().data());
        GridFightSpotLights.reconcile(run);
        GridFightTrailblaze.reconcile(run,engine());
        run.lastBattleDamage=damage.toByteArray();
        int oldExp=progress.seasonExp,oldDivision=progress.currentDivisionId,oldCleared=progress.highestClearedDivision,oldWeekly=progress.weeklyScore;
        var oldPortals=new ArrayList<>(progress.discoveredPortals);var oldAugs=new ArrayList<>(progress.discoveredAugments);
        var oldRoles=new ArrayList<>(progress.discoveredRoles);var oldEquips=new ArrayList<>(progress.discoveredEquips);
        try{
            if(result.ended()&&result.victory()&&!engine().data().tutorial(run.divisionId))GridFightProgression.awardClear(progress,run,engine());
            if(completed&&won)progress.weeklyScore=Math.addExact(progress.weeklyScore,1500);
            if(run.portal!=0&&!progress.discoveredPortals.contains(run.portal))progress.discoveredPortals.add(run.portal);
            for(int aid:run.investments)if(!progress.discoveredAugments.contains(aid))progress.discoveredAugments.add(aid);
            for(var role:run.roles)if(!progress.discoveredRoles.contains(role.roleId))progress.discoveredRoles.add(role.roleId);
            for(var eq:run.equipment)if(!progress.discoveredEquips.contains(eq.equipmentId))progress.discoveredEquips.add(eq.equipmentId);
            progress.run=run;persist();
        }catch(RuntimeException failure){
            progress.run=previousRun;progress.seasonExp=oldExp;progress.currentDivisionId=oldDivision;progress.highestClearedDivision=oldCleared;
            progress.weeklyScore=oldWeekly;progress.discoveredPortals=oldPortals;progress.discoveredAugments=oldAugs;progress.discoveredRoles=oldRoles;progress.discoveredEquips=oldEquips;
            throw failure;
        }
        player.setInstance(null);
        var sync=run.investmentEffects.isEmpty()?GridFightPackets.sync(run,engine(),before,0,false):GridFightPackets.investmentSync(run,previousRun,engine(),0,false);
        if(run.investmentEffects.isEmpty()){GridFightSpotLights.transition(sync.getMutableResultList().get(0),previousRun,run,engine());GridFightTrailblaze.transition(sync.getMutableResultList().get(0),previousRun,run,engine());}
        var newEquipment=run.equipment.stream().filter(item->!oldEquipment.contains(item.id)).toList();
        if(!newEquipment.isEmpty()&&run.investmentEffects.isEmpty()){
            var reward=GridFightProtocol4752.GridFightSyncUpdateResultScNotify.newInstance();
            var items=reward.getMutableResultList().next().setUpdateSourceValue(19).getMutableUpdateDynamicList().next().getMutableAddGameItemInfo();
            for(var item:newEquipment)items.getMutableGridFightEquipmentList().next().setUniqueId(item.id).setGridFightEquipmentId(item.equipmentId);
            for(var delta:sync.getResultList())reward.addResultList(delta);sync=reward;
        }
        var changes=sync.getMutableResultList().next();
        changes.getMutableUpdateDynamicList().next().getMutableLineupHp().setCurrentHp(run.hp).setMaxHp(run.maxHp);
        changes.getMutableUpdateDynamicList().next().setKeepWinCount(run.wins);
        if(run.investmentEffects.isEmpty())for(var orb:addedOrbs)changes.getMutableUpdateDynamicList().next().getMutableOrbInfo().setUniqueId(orb.id).setOrbItemId(orb.itemId);
        GridFightPackets.send(player,GridFightSyncUpdateResultScNotify,sync);
        var end=GridFightProtocol4752.GridFightEndBattleStageNotify.newInstance().setRouteId(run.routeId).setChapterId(node.chapter()).setSectionId(node.section())
            .setBasicGold(result.basicGold()).setInterestGold(result.interestGold()).setKeepWinGold(result.streakGold())
            .setPreviousKeepWinCount(result.previousWins()).setKeepWinCount(run.wins).setProgressPercent(result.progress())
            .setIsPerfectFinish(result.progress()==100).setLineupHpBefore(result.previousHp()).setLineupHpAfter(run.hp).setMaxLineupHp(run.maxHp)
            .setDeadLinePercent(GridFightCatalog.number(engine().data().penalties.get(penaltyId),"ThresholdPosition"));
        end.setDamageStatistics(damage);
        int addedExp=Math.subtractExact(run.exp,previousRun.exp);
        for(int previousLevel=previousRun.level;previousLevel<run.level;previousLevel++)
            addedExp=Math.addExact(addedExp,GridFightCatalog.number(engine().data().levels.get(previousLevel),"LevelUpExp"));
        var level=end.getMutableLevelUpdateInfo().setAddedExp(Math.max(0,addedExp));
        level.getMutablePreviousLevelInfo().setLevel(previousRun.level).setExp(previousRun.exp).setMaxExp(GridFightCatalog.number(engine().data().levels.get(previousRun.level),"LevelUpExp"));
        level.getMutableCurrentLevelInfo().setLevel(run.level).setExp(run.exp).setMaxExp(GridFightCatalog.number(engine().data().levels.get(run.level),"LevelUpExp"));
        GridFightPackets.send(player,GridFightEndBattleStageNotify,end);
        if(result.ended()){
            GridFightPackets.send(player,GridFightSyncKeepWinCntNotify,GridFightProtocol4752.GridFightSyncKeepWinCntNotify.newInstance().setKeepWinCount(run.wins));
            if(run.settlementCreditVersion!=0){var offering=new emu.lunarcore.server.packet.BasePacket(emu.lunarcore.server.packet.CmdId.OfferingInfoScNotify);offering.setData(GridFightOffering.notification(progress,engine().data()));player.sendPacket(offering);}
            GridFightPackets.send(player,GridFightSettleNotify,settle(run,result.victory()?3:2));
        }else GridFightPackets.send(player,GridFightSyncUpdateResultScNotify,GridFightPackets.sync(run,engine(),GridFightPackets.roleSnapshot(run),0));
        run.investmentEffects.clear();
    
    }}
}
