package emu.lunarcore.game.rogue;

import java.util.*;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.rogue4752.RogueProtocol4752.*;

/** Choose one owned blessing within the pinned option's rarity range, then choose its replacement. */
final class RogueBlessingReforge {
    private RogueBlessingReforge() {}

    static RogueProgress.BlessingReforge plan(RogueProgress.Run run, List<RogueProgress.Blessing> owned,
            long random, int sourceGroup, int rewardGroup, int hint, List<Integer> sourceRarities) {
        if (run.pending()) throw new IllegalArgumentException("Another Rogue reward is pending");
        var result = new RogueProgress.BlessingReforge();
        result.dropQueue = Math.addExact(run.actionSeq, 2); result.randomState = random; result.rewardHint = hint;
        var sourceIds = new HashSet<Integer>();
        for (var buff : RogueGameData.pool(sourceGroup)) sourceIds.add(buff.MazeBuffID);
        // Opaque source groups may include more rarities than the current option text permits.
        var allowedRarityIds = new HashSet<Integer>();
        for (int rarity : sourceRarities) {
            if(rarity<1||rarity>3)throw new IllegalArgumentException("Invalid donation rarity");
            for(var buff:RogueGameData.pool(100000+rarity))allowedRarityIds.add(buff.MazeBuffID);
        }
        var rewards = new TreeMap<Integer, RogueGameData.Buff>();
        for (var buff : RogueGameData.pool(rewardGroup))
            if (buff.MazeBuffLevel == 1 && RogueManager.allowedBuff(run, buff)) rewards.putIfAbsent(buff.MazeBuffID, buff);
        result.rewardPool.addAll(rewards.values().stream().map(RogueGameData.Buff::getId).toList());
        var seen = new HashSet<Integer>();
        for (var buff : owned) {
            if (!seen.add(buff.id)) throw new IllegalArgumentException("Duplicate owned blessing");
            if (sourceIds.contains(buff.id) && allowedRarityIds.contains(buff.id) && RogueGameData.buff(buff.id, buff.level) != null
                    && !available(run, owned, result.rewardPool, buff.id).isEmpty())
                result.candidates.add(new RogueProgress.Blessing(buff.id, buff.level));
        }
        result.candidates.sort(Comparator.comparingInt(b -> b.id));
        if (result.candidates.isEmpty()) throw new IllegalArgumentException("No valid blessing exchange");
        return result;
    }

    private static List<Integer> available(RogueProgress.Run run, List<RogueProgress.Blessing> owned, List<Integer> pool, int dropped) {
        var retained = new HashSet<Integer>();
        for (var buff : owned) if (buff.id != dropped) retained.add(buff.id);
        return pool.stream().distinct().filter(key -> {
            var buff = RogueGameData.buffKey(key);
            return buff != null && buff.MazeBuffLevel == 1 && RogueManager.allowedBuff(run, buff) && !retained.contains(buff.MazeBuffID);
        }).sorted().toList();
    }

    private static RogueProgress.BlessingReforge copy(RogueProgress.BlessingReforge source) {
        var result = new RogueProgress.BlessingReforge();
        result.dropQueue=source.dropQueue; result.rewardQueue=source.rewardQueue; result.droppedBuffId=source.droppedBuffId;
        result.selectedBuffId=source.selectedBuffId; result.rewardHint=source.rewardHint; result.randomState=source.randomState; result.complete=source.complete;
        result.candidates.addAll(source.candidates); result.rewardPool.addAll(source.rewardPool); return result;
    }

    private static int roll(RogueProgress.BlessingReforge state, int bound) {
        long x=state.randomState==0?0x4d595df4d0f33173L:state.randomState;
        x^=x<<13; x^=x>>>7; x^=x<<17; state.randomState=x;
        return (int)Long.remainderUnsigned(x,bound);
    }

    private static byte[] reply(int code, int queue) {
        var response=HandleRogueCommonPendingActionScRsp.newInstance().setRetcode(code);
        if(code==0)response.setQueuePosition(queue).setBFNEPPCNOOI(queue);
        return response.toByteArray();
    }

    /** Called under the player lock. A journal survives completion solely to acknowledge retries. */
    static byte[] handle(Player player, RogueProgress.Run run, OFEDNNJIJFL request) {
        var state=run.blessingReforge;
        if(state==null)return null;
        int queue=request.getMPLGEEGOAMC();
        boolean dropping=request.hasGBIIFGDGBKH(), selecting=request.hasDLKIKBIDJDB();
        if(state.complete && queue!=state.dropQueue && queue!=state.rewardQueue)return null;
        var instance=player.getInstance(RogueInstance.class); var scene=player.getScene();
        if(instance==null || instance.getRun()!=run || scene==null || !instance.owns(scene.getPlaneId(),scene.getFloorId()))return reply(1,0);
        if(dropping && queue==state.dropQueue && state.droppedBuffId!=0)
            return reply(request.getGBIIFGDGBKH().getNNNJECNENGA()==state.droppedBuffId?0:1,queue);
        if(selecting && queue==state.rewardQueue && state.complete)
            return reply(request.getDLKIKBIDJDB().getBAOFIGFFMLN()==state.selectedBuffId?0:1,queue);
        if(state.complete || queue!=run.actionSeq)return reply(1,0);
        var next=copy(state); var blessings=new ArrayList<>(run.blessings);
        RogueProgress.Blessing removed=null; RogueGameData.Buff added=null; List<Integer> draft;
        if(dropping && state.droppedBuffId==0 && queue==state.dropQueue) {
            int id=request.getGBIIFGDGBKH().getNNNJECNENGA();
            var candidate=state.candidates.stream().filter(b->b.id==id).findFirst().orElse(null);
            removed=blessings.stream().filter(b->candidate!=null && b.id==id && b.level==candidate.level).findFirst().orElse(null);
            if(removed==null)return reply(1,0);
            var candidates=new ArrayList<>(available(run,blessings,state.rewardPool,id));
            if(candidates.isEmpty())return reply(1,0);
            draft=new ArrayList<>();
            while(draft.size()<3 && !candidates.isEmpty())draft.add(candidates.remove(roll(next,candidates.size())));
            blessings.remove(removed); next.droppedBuffId=id; next.rewardQueue=Math.addExact(queue,2);
        } else if(selecting && state.droppedBuffId!=0 && queue==state.rewardQueue) {
            int id=request.getDLKIKBIDJDB().getBAOFIGFFMLN();
            added=run.draft.stream().filter(state.rewardPool::contains).map(RogueGameData::buffKey)
                .filter(b->b!=null && b.MazeBuffID==id && b.MazeBuffLevel==1 && RogueManager.allowedBuff(run,b)).findFirst().orElse(null);
            if(added==null || blessings.stream().anyMatch(b->b.id==id))return reply(1,0);
            blessings.add(new RogueProgress.Blessing(id,added.MazeBuffLevel)); next.selectedBuffId=id; next.complete=true; draft=new ArrayList<>();
        } else return reply(1,0);
        var oldBlessings=run.blessings; var oldDraft=run.draft; var oldPool=run.draftPool;
        int oldCount=run.pendingDrafts, oldQueue=run.actionSeq, oldRolls=run.rerolls, oldLimit=run.rerollLimit;
        try {
            run.blessingReforge=next; run.blessings=blessings; run.draft=draft; run.draftPool=new ArrayList<>(next.rewardPool);
            run.actionSeq=next.rewardQueue; run.pendingDrafts=next.complete?0:1; run.rerolls=0; run.rerollLimit=0;
            if(next.complete)player.getRogueManager().offerResonance(run);
            player.save();
        } catch(RuntimeException error) {
            run.blessingReforge=state; run.blessings=oldBlessings; run.draft=oldDraft; run.draftPool=oldPool;
            run.pendingDrafts=oldCount; run.actionSeq=oldQueue; run.rerolls=oldRolls; run.rerollLimit=oldLimit; throw error;
        }
        if(removed!=null)player.sendPacket(NativeRogue4752.packet(5698,NativeRogue4752.removeBuffResult(removed.id,removed.level,queue)));
        if(added!=null)player.sendPacket(NativeRogue4752.packet(5698,NativeRogue4752.buffResult(added.MazeBuffID,added.MazeBuffLevel,queue)));
        player.getRogueManager().refreshDoors(); return reply(0,queue);
    }
}
